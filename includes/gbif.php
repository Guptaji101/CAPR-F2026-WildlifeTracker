<?php
/**
 * gbif.php — GBIF API wrapper with retry + fallback
 */

require_once __DIR__ . '/config.php';

function gbif_config(): array
{
    return app_config()['gbif'];
}

// --- Ray-finned fish -------------------------------------------------------------
// GBIF no longer links most ray-finned fish (carp, loach, snakehead, medaka, …) to their class
// Actinopterygii (key 204): their records have phylum Chordata, an order, but no class. So a
// filter on key 204 missed almost every fish, and the app showed these fish as invertebrates.
// These are the 46 fish orders that GBIF leaves without a class (found 19 Oct 2026 from GBIF's
// own data: chordate orders with records and no class; the sea-squirt relatives Copelata are
// left out because they are not fish).
const FISH_ORDER_KEYS = [
    587, 549, 590, 1153, 538, 588, 1313, 495, 708, 772, 1103, 537, 499, 1068, 547, 548, 1067, 550,
    773, 496, 1306, 497, 498, 1162, 1305, 1308, 774, 1106, 1167, 888, 1163, 1165, 1069, 1307, 1310,
    890, 1104, 889, 494, 1166, 1164, 1312, 1311, 589, 1107, 1105,
];
const FISH_CLASS_KEY = 204;   // Actinopterygii, the Fish key used by the Map page and the Encyclopedia

// When the Fish key is requested, also request the fish orders, so no fish is missed
function gbif_expand_taxa(array $taxonKeys): array {
    return in_array(FISH_CLASS_KEY, $taxonKeys) ? array_values(array_unique([...$taxonKeys, ...FISH_ORDER_KEYS])) : $taxonKeys;
}

// The class of a GBIF record or species; "Actinopterygii" for the fish that GBIF gives no class
function gbif_class(array $r): ?string {
    if (!empty($r['class'])) return $r['class'];
    return in_array((int)($r['orderKey'] ?? 0), FISH_ORDER_KEYS) ? 'Actinopterygii' : null;
}

// The most records one sightings search may load. GBIF sends at most 300 per request, so above 300
// they come in pages (gbif_pages), fetched at the same time.
const GBIF_MAX_RECORDS = 1000;

// cURL settings for a GBIF request with $left seconds to go. GBIF does not compress its answers
// (150 records ≈ 1 MB), so on a slow connection a good answer can take 10–20 seconds to arrive: a
// request is therefore only stopped if GBIF cannot be reached within 10 seconds or the data stops
// flowing (under 2 KB/s for 8 seconds), never while it is still arriving.
function gbif_curl_options(int $left): array
{
    return [
        CURLOPT_RETURNTRANSFER   => true,
        CURLOPT_CONNECTTIMEOUT   => min(10, $left),
        CURLOPT_LOW_SPEED_LIMIT  => 2048,   // bytes per second…
        CURLOPT_LOW_SPEED_TIME   => 8,      // …for 8 seconds = stalled
        CURLOPT_TIMEOUT          => $left,
        CURLOPT_ENCODING         => '',
        CURLOPT_USERAGENT        => 'CAPR-F2026-WildlifeTracker/1.0 (student project)',
        CURLOPT_HTTPHEADER       => ['Accept: application/json'],
    ];
}

// The animal groups of the Map page with their GBIF keys (the same keys as GROUPS in app.js)
const ANIMAL_GROUP_KEYS = [
    'mammals'       => [359],
    'birds'         => [212],
    'reptiles'      => [11592253, 11418114, 11493978],
    'amphibians'    => [131],
    'fish'          => [204, 121, 119, 11881065],
    'invertebrates' => [54, 52, 42, 43, 50, 53, 108, 105, 5967481, 55, 110, 91, 64, 74, 22, 5959089, 14, 63, 51, 5963150, 75, 356, 207],
];

// The sightings near a place (15 Dec: rewritten). Before, the first 75 records of "the last 11
// months" were taken, but GBIF does not sort by date: near Ulsan no mammal was shown, although
// deer were seen later than every animal in the list. Now, in three steps:
//   1. ask GBIF for the dates and the number of records of each animal group (no records yet);
//   2. share the list fairly between the groups (gbif_shares), so every group that lives there appears;
//   3. load the newest records of each group and choose different species first (gbif_mix_species).
function gbif_search_nearby(
    float $lat, float $lng, float $radiusKm = 10,
    array $taxonKeys = [], ?string $fromDate = null,
    ?string $toDate = null, int $limit = 50, bool $allKorea = false
): array {
    $deadline = microtime(true) + 40;   // for all requests together
    $limit = min($limit, GBIF_MAX_RECORDS);
    // The circle around the place (GBIF accepts up to 100 km), or all of South Korea ("See … on the map", 24 Nov)
    $area = $allKorea ? ['country' => 'KR'] : ['geoDistance' => $lat . ',' . $lng . ',' . min($radiusKm, 100) . 'km'];
    $base = gbif_config()['base_url'] . '/occurrence/search?' . http_build_query($area + [
        'hasCoordinate' => 'true',
        // Records whose coordinates GBIF flagged as wrong (swapped, zero, outside the country) are
        // left out, so no pin lands in the sea or in the wrong place (16 Nov)
        'hasGeospatialIssue' => 'false',
        'kingdomKey'    => 1,
    ]);
    $today = date('Y-m-d');
    $period = $fromDate || $toDate ? '&eventDate=' . urlencode(($fromDate ?: '*') . ',' . ($toDate ?: $today)) : '';

    // The parts of the list: one per animal group, or a single part for an animal search ("deer")
    $parts = [];
    foreach (ANIMAL_GROUP_KEYS as $group => $keys) {
        $keys = $taxonKeys ? array_intersect($keys, $taxonKeys) : $keys;
        if ($keys) $parts[$group] = $keys;
    }
    if (array_diff($taxonKeys, array_merge(...array_values(ANIMAL_GROUP_KEYS)))) $parts = ['animals' => $taxonKeys];
    $urls = [];
    foreach ($parts as $name => $keys) {
        $urls[$name] = $base;
        // GBIF ORs repeated taxonKey parameters
        foreach (gbif_expand_taxa(array_values($keys)) as $key) $urls[$name] .= '&taxonKey=' . (int)$key;
    }

    // Step 1: the number of records of each part, and how many on each date (a GBIF "facet").
    // 'all' = the total of every animal, also the few that GBIF puts in no group.
    $ask = array_map(fn($u) => $u . $period . '&limit=0&facet=eventDate&facetLimit=1000', $urls);
    if (!$taxonKeys) $ask['all'] = $base . $period . '&limit=0';
    $info = gbif_get_all($ask, $deadline);
    $partial = in_array(null, $info, true);
    $info = array_filter($info);
    if (!array_intersect_key($info, $parts)) {
        $test = gbif_occurrence_request($base . $period . '&limit=0', $deadline);
        if (!empty($test['rejected'])) return ['error' => $test['error']];
        // GBIF unreachable: return sample fallback (NFR-04)
        return [
            'error'     => $test['error'] ?? 'GBIF did not answer',
            'fallback'  => true,
            'results'   => gbif_sample_fallback($lat, $lng),
            'count'     => 5,
        ];
    }
    $counts = $dates = $again = [];
    foreach ($parts as $name => $keys) {
        if (!isset($info[$name])) continue;
        $counts[$name] = $info[$name]['count'] ?? 0;
        $dates[$name] = gbif_day_counts($info[$name], $toDate ?: $today);
        // GBIF lists at most 1000 dates, those with the most records first. Where there are more
        // (birds around Seoul) the newest could be missing: ask again for the last year only.
        if (count($info[$name]['facets'][0]['counts'] ?? []) >= 1000) {
            $yearAgo = date('Y-m-d', strtotime(($toDate ?: $today) . ' -1 year'));
            $again[$name] = $urls[$name] . '&limit=0&facet=eventDate&facetLimit=1000&eventDate='
                . urlencode(max($yearAgo, $fromDate ?: '') . ',' . ($toDate ?: $today));
        }
    }
    foreach (gbif_get_all($again, $deadline) as $name => $year) {
        if ($year) $dates[$name] = gbif_day_counts($year, $toDate ?: $today) + $dates[$name];
        else $partial = true;
    }

    // Step 2: how many records of the list each part gets
    $shares = gbif_shares($counts, $limit);

    // Step 3: load the newest records of each part. Three times as many as its share (at most 100),
    // so there are different species to choose from; all requests at the same time.
    $requests = [];
    foreach ($shares as $name => $share) {
        if (!$share) continue;
        $want = count($taxonKeys) === 1 ? $share : max($share, min(100, 3 * $share));
        if ($counts[$name] <= $want) {   // few records: simply all of them
            $requests += gbif_pages("$name|all", $urls[$name] . $period, $counts[$name]);
            continue;
        }
        // Go back day by day until there are enough records. GBIF's order inside a request does not
        // matter then: every day is loaded completely, except the oldest one.
        krsort($dates[$name]);
        $have = 0;
        $newer = null;   // the oldest day that is loaded completely
        foreach ($dates[$name] as $day => $n) {
            if ($have + $n > $want) {
                $requests += gbif_pages("$name|day", $urls[$name] . "&eventDate=$day", $want - $have);
                break;
            }
            $have += $n;
            $newer = $day;
        }
        if ($newer) $requests += gbif_pages("$name|new", $urls[$name] . '&eventDate=' . urlencode($newer . ',' . ($toDate ?: $today)), $have);
        // Not enough records with a date (55 of 93 deer records near Ulsan have none): ask without
        // dates too. That can repeat records, so ask for enough to cover them; repeats are removed below.
        if (array_sum($dates[$name]) < $want) {
            $requests += gbif_pages("$name|rest", $urls[$name] . $period, min($counts[$name], $want + $have));
        }
    }
    $records = [];
    foreach (gbif_get_all($requests, $deadline) as $id => $answer) {
        if (!$answer) { $partial = true; continue; }
        $name = explode('|', $id)[0];
        foreach ($answer['results'] ?? [] as $r) $records[$name][$r['key']] = $r;   // no repeats
    }
    $results = [];
    foreach ($records as $name => $list) array_push($results, ...array_slice(gbif_mix_species($list), 0, $shares[$name]));

    // The whole list newest first; records without a date go last
    usort($results, 'gbif_newer');
    return ['count' => $info['all']['count'] ?? array_sum($counts), 'results' => $results, 'partial' => $partial];
}

// For sorting: the newer record first, records without a date last
function gbif_newer(array $a, array $b): int
{
    return strcmp($b['eventDate'] ?? '', $a['eventDate'] ?? '');
}

// Shares a list of $limit places between the groups: the same number each; what a small group does
// not need goes to the others. [mammals 399, birds 5562, reptiles 8], 75 -> [34, 33, 8]
function gbif_shares(array $counts, int $limit): array
{
    asort($counts);   // smallest group first
    $shares = [];
    $left = count($counts);
    foreach ($counts as $name => $count) {
        $shares[$name] = min($count, intdiv($limit, $left));
        $limit -= $shares[$name];
        $left--;
    }
    return $shares;
}

// The newest record of every species first, then the second newest of every species, and so on, so
// one common animal (92 water deer) does not push the others out of the list
function gbif_mix_species(array $records): array
{
    usort($records, 'gbif_newer');
    $seen = $rounds = [];
    foreach ($records as $r) {
        $species = $r['speciesKey'] ?? $r['scientificName'] ?? '';
        $seen[$species] = ($seen[$species] ?? 0) + 1;
        $rounds[$seen[$species]][] = $r;
    }
    return array_merge(...array_values($rounds));
}

// A GBIF eventDate facet as [day => number of records], up to the last day. "2026-06-11T10:25" counts
// for its day; dates without a day ("2019") are left out and treated like records without a date.
function gbif_day_counts(array $answer, string $lastDay): array
{
    $days = [];
    foreach ($answer['facets'][0]['counts'] ?? [] as $c) {
        $day = substr($c['name'], 0, 10);
        if (preg_match('/^\d{4}-\d\d-\d\d(T[^\/]*)?$/', $c['name']) && $day <= $lastDay) $days[$day] = ($days[$day] ?? 0) + $c['count'];
    }
    return $days;
}

// The requests for $want records of one search: pages of 300, the most GBIF sends at once
function gbif_pages(string $id, string $url, int $want): array
{
    $pages = [];
    for ($offset = 0; $offset < $want; $offset += 300) {
        $pages["$id|$offset"] = $url . '&limit=' . min(300, $want - $offset) . '&offset=' . $offset;
    }
    return $pages;
}

// Several GBIF requests at the same time; the ones that fail are tried once more
function gbif_get_all(array $urls, float $deadline): array
{
    if (!$urls) return [];
    $seconds = fn() => (int)floor($deadline - microtime(true));
    if ($seconds() < 3) return array_map(fn() => null, $urls);
    $answers = gbif_get_many($urls, min(25, $seconds()));
    $failed = array_filter($urls, fn($id) => $answers[$id] === null, ARRAY_FILTER_USE_KEY);
    if ($failed && $seconds() > 4) {
        sleep(1);
        $answers = array_replace($answers, gbif_get_many($failed, $seconds()));
    }
    return $answers;
}

// The sighting of these animals in South Korea that is nearest to a place (24 Nov), for an animal
// search that finds nothing inside the radius. Rare animals have few records, so the first 300 hold
// all of them (the musk deer has one); a common animal is found inside the radius anyway.
// Returns the GBIF record with 'distanceKm', null when there is none, or false when GBIF failed.
function gbif_nearest_sighting(float $lat, float $lng, array $taxonKeys, ?string $fromDate, ?string $toDate): array|null|false
{
    $query = http_build_query(['country' => 'KR', 'hasCoordinate' => 'true', 'hasGeospatialIssue' => 'false',
        'kingdomKey' => 1, 'limit' => 300]);
    foreach (gbif_expand_taxa($taxonKeys) as $key) $query .= '&taxonKey=' . (int)$key;
    if ($fromDate || $toDate) $query .= '&eventDate=' . urlencode(($fromDate ?: '*') . ',' . ($toDate ?: '*'));
    $data = gbif_get(gbif_config()['base_url'] . '/occurrence/search?' . $query);
    if ($data === null) return false;
    $best = null;
    foreach ($data['results'] ?? [] as $r) {
        if (!isset($r['decimalLatitude'], $r['decimalLongitude'])) continue;
        // distance on the globe (haversine formula), in km
        $dLat = deg2rad($r['decimalLatitude'] - $lat);
        $dLng = deg2rad($r['decimalLongitude'] - $lng);
        $a = sin($dLat / 2) ** 2 + cos(deg2rad($lat)) * cos(deg2rad($r['decimalLatitude'])) * sin($dLng / 2) ** 2;
        $km = 6371 * 2 * asin(min(1, sqrt($a)));
        if ($best === null || $km < $best['distanceKm']) $best = $r + ['distanceKm' => $km];
    }
    return $best;
}

// One GBIF occurrence search with retries. Returns GBIF's JSON, or ['error' => …] with
// 'rejected' => true when GBIF refused the request (retrying or sample data would not help).
function gbif_occurrence_request(string $url, float $deadline): array
{
    // Try up to 3 times with backoff, within the deadline (settings: gbif_curl_options).
    // (A fixed 15-second cut-off threw away slow but working answers and showed sample data.)
    $lastError = 'No time left for GBIF';
    for ($attempt = 1; $attempt <= 3; $attempt++) {
        $left = (int)floor($deadline - microtime(true));
        if ($left < 3) break;   // not enough time left for a useful attempt
        $ch = curl_init($url);
        curl_setopt_array($ch, gbif_curl_options($left));
        $raw  = curl_exec($ch);
        $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $err  = curl_error($ch);
        curl_close($ch);

        // Success
        if ($raw !== false && $code === 200) {
            $json = json_decode($raw, true);
            if ($json) return $json;
            $lastError = 'Invalid JSON';
        } elseif ($code >= 400 && $code < 500 && $code !== 429) {
            // GBIF is reachable but rejected the request (e.g. a bad date range):
            // retrying won't help, and showing sample data would hide the real problem
            return ['error' => "GBIF rejected the request (HTTP $code)", 'rejected' => true];
        } else {
            $lastError = $err ?: "HTTP $code";
        }

        // Wait before retrying (1s, 2s, 3s)
        if ($attempt < 3) sleep($attempt);
    }
    return ['error' => $lastError];
}

/**
 * Sample fallback data used when GBIF is unavailable.
 * Ensures the app NEVER shows a broken demo.
 */
function gbif_sample_fallback(float $lat, float $lng): array
{
    // Real GBIF records from around Busan (sampled earlier)
    return [
        [
            'key' => 1, 'speciesKey' => 8381387,
            'scientificName' => 'Reishia bronni (Dunker, 1860)',
            'vernacularName' => null,
            'class' => 'Gastropoda',
            'decimalLatitude' => $lat + 0.02,
            'decimalLongitude' => $lng + 0.02,
            'eventDate' => '2012-07-27',
            'country' => 'Korea, Republic of',
            'locality' => 'Saha-gu',
        ],
        [
            'key' => 2, 'speciesKey' => 2481197,
            'scientificName' => 'Larus crassirostris',
            'vernacularName' => 'Black-tailed Gull',
            'class' => 'Aves',
            'decimalLatitude' => $lat - 0.03,
            'decimalLongitude' => $lng + 0.01,
            'eventDate' => '2020-05-14',
            'country' => 'Korea, Republic of',
            'locality' => 'Busan',
        ],
        [
            'key' => 3, 'speciesKey' => 5231198,
            'scientificName' => 'Passer montanus',
            'vernacularName' => 'Eurasian Tree Sparrow',
            'class' => 'Aves',
            'decimalLatitude' => $lat + 0.01,
            'decimalLongitude' => $lng - 0.02,
            'eventDate' => '2019-08-02',
            'country' => 'Korea, Republic of',
            'locality' => 'Busanjin-gu',
        ],
        [
            'key' => 4, 'speciesKey' => 2437761,
            'scientificName' => 'Apodemus agrarius',
            'vernacularName' => 'Striped Field Mouse',
            'class' => 'Mammalia',
            'decimalLatitude' => $lat - 0.01,
            'decimalLongitude' => $lng - 0.01,
            'eventDate' => '2018-10-11',
            'country' => 'Korea, Republic of',
            'locality' => 'Busan',
        ],
        [
            'key' => 5, 'speciesKey' => 2440954,
            'scientificName' => 'Cervus nippon',
            'vernacularName' => 'Sika Deer',
            'class' => 'Mammalia',
            'decimalLatitude' => $lat + 0.04,
            'decimalLongitude' => $lng + 0.03,
            'eventDate' => '2017-04-08',
            'country' => 'Korea, Republic of',
            'locality' => 'Gyeongsangnam-do',
        ],
    ];
}

/**
 * Simple GET request to GBIF (one attempt). Returns the decoded JSON, or null on any error.
 * Used by species.php and encyclopedia.php. The optional $status receives GBIF's HTTP status
 * (0 if GBIF could not be reached), so a caller can tell "not found" (404) from an outage.
 */
function gbif_get(string $url, ?int &$status = null): ?array {
    $ch = curl_init($url);
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_TIMEOUT        => 15,
        CURLOPT_ENCODING       => '',
        CURLOPT_USERAGENT      => 'CAPR-F2026-WildlifeTracker/1.0 (student project)',
        CURLOPT_HTTPHEADER     => ['Accept: application/json'],
    ]);
    $raw  = curl_exec($ch);
    $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    $status = $raw === false ? 0 : (int)$code;
    if ($raw === false || $code !== 200) return null;
    return json_decode($raw, true);
}

// Several GBIF requests at the same time (17 Nov): photos.php and the "extras" (Listen, When to see
// it) asked GBIF 2–3 times one after another, which took about 4 seconds the first time an animal
// was opened. Sent together they take as long as the slowest one. Answers come back with the same
// keys as $urls; a request that fails gives null, like gbif_get. $seconds = how long to wait: a
// request also counts as stalled only after that time, because a busy GBIF can need more than 8
// seconds before its first byte arrives (12 Dec).
function gbif_get_many(array $urls, int $seconds = 15): array {
    $mh = curl_multi_init();
    $handles = [];
    foreach ($urls as $k => $url) {
        $ch = curl_init($url);
        curl_setopt_array($ch, gbif_curl_options($seconds));
        if ($seconds > 15) curl_setopt($ch, CURLOPT_LOW_SPEED_TIME, $seconds);
        curl_multi_add_handle($mh, $ch);
        $handles[$k] = $ch;
    }
    do {
        $status = curl_multi_exec($mh, $running);
        if ($running) curl_multi_select($mh);
    } while ($running && $status === CURLM_OK);
    $answers = [];
    foreach ($handles as $k => $ch) {
        $raw = curl_multi_getcontent($ch);
        $answers[$k] = curl_getinfo($ch, CURLINFO_HTTP_CODE) === 200 && $raw ? json_decode($raw, true) : null;
        curl_multi_remove_handle($mh, $ch);
        curl_close($ch);
    }
    curl_multi_close($mh);
    return $answers;
}

// iNaturalist photos (most photos on GBIF) are linked as the full-size original, often 1–5 MB. The
// same photo also exists as "large" (1024 px), several times smaller and big enough for the window
// and the photo viewer (17 Nov: the slideshow was slow to load).
function smaller_photo(string $url): string {
    return preg_replace('~^(https://inaturalist-open-data\.s3\.amazonaws\.com/photos/\d+/)original\.~', '$1large.', $url);
}

// "http://creativecommons.org/licenses/by-nc/4.0/" -> "CC BY-NC"; public domain -> "CC0"
function short_license(?string $url): string {
    if (!$url) return '';
    if (preg_match('~/(publicdomain|zero)/~', $url)) return 'CC0';
    return preg_match('~/licenses/([a-z\-]+)/~', $url, $m) ? 'CC ' . strtoupper($m[1]) : '';
}
