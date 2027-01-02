"""Chooses junctions on the roads of Denmark, and writes the road distances between neighbors."""

import argparse
import heapq
import http.client
import json
import math
import random
import threading
import time
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor

SOUTH, NORTH, WEST, EAST = 54.5, 57.8, 8.0, 15.25
GRID_KM = 1.5
# A place without a road this close is in the sea.
SNAP_KM = 1.5
# The roads that many of these routes use are the important ones.
ROUTES = 6000
FEWEST_ROUTES = 3
JUNCTION_GAP_KM = 3.5
# Small islands and remote areas have no important junctions. They get other points.
LARGEST_GAP_KM = 5
# Two points are neighbors if each way through a third point is slower than this.
SLOWER = 1.05
SLOWER_SECONDS = 30
CANDIDATES = 80
CHUNK = 250
TEST_PLACES = 160
THREADS = 8

# These values must be the same in RoadDistances.kt.
ROAD_FACTOR = 1.3
NEAR_POINTS = 3
METERS_PER_SECOND = 14
LONG_KM = 20
DETOUR_KM = 10

local = threading.local()


def ask(server, path, seconds=5, allow=()):
    """The server closes a connection after some questions, and it needs time to start."""
    give_up = time.monotonic() + seconds
    while True:
        if not hasattr(local, "connection"):
            local.connection = http.client.HTTPConnection(server, timeout=120)
        try:
            local.connection.request("GET", path)
            answer = json.loads(local.connection.getresponse().read())
            break
        except (OSError, http.client.HTTPException):
            del local.connection
            if time.monotonic() > give_up:
                raise
            time.sleep(0.01)
    if answer["code"] not in ("Ok", *allow):
        raise RuntimeError(f"{answer} for {path[:100]}")
    return answer


def line_km(a, b):
    lat1, lon1, lat2, lon2 = map(math.radians, (*a, *b))
    h = math.sin((lat2 - lat1) / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin((lon2 - lon1) / 2) ** 2
    return 2 * 6371.0088 * math.asin(math.sqrt(h))


def in_parallel(function, values):
    with ThreadPoolExecutor(THREADS) as pool:
        return list(pool.map(function, values))


def nearest_road(server, place):
    answer = ask(server, f"/nearest/v1/driving/{place[1]:.5f},{place[0]:.5f}?exclude=ferry")
    lon, lat = answer["waypoints"][0]["location"]
    return round(lat, 4), round(lon, 4)


def grid():
    lat_step = GRID_KM / 111.2
    lon_step = lat_step / math.cos(math.radians(56))
    return [
        (SOUTH + row * lat_step, WEST + column * lon_step)
        for row in range(int((NORTH - SOUTH) / lat_step))
        for column in range(int((EAST - WEST) / lon_step))
    ]


def on_roads(server, places):
    roads = in_parallel(lambda place: nearest_road(server, place), places)
    return sorted({road for place, road in zip(places, roads) if line_km(place, road) <= SNAP_KM})


def junctions(server, places, rnd):
    """The junctions on the routes between random places, with the most important one first.

    A motorway has a road for each direction, so a point on it is wrong for half of the cars.
    That is why these routes do not use motorways. The distances do.
    """

    def route(pair):
        (lat1, lon1), (lat2, lon2) = pair
        path = f"/route/v1/driving/{lon1},{lat1};{lon2},{lat2}?overview=full&geometries=geojson&exclude=motorway"
        answer = ask(server, path, allow=("NoRoute",))
        if answer["code"] != "Ok":
            return []
        line = [(round(lat, 4), round(lon, 4)) for lon, lat in answer["routes"][0]["geometry"]["coordinates"]]
        return [place for i, place in enumerate(line) if i == 0 or place != line[i - 1]]

    pairs = [rnd.sample(places, 2) for _ in range(ROUTES)]
    uses = Counter()
    ends = defaultdict(set)
    for line in in_parallel(route, pairs):
        uses.update(set(line))
        for a, b in zip(line, line[1:]):
            ends[a].add(b)
            ends[b].add(a)
    found = [(-count, place) for place, count in uses.items() if count >= FEWEST_ROUTES and len(ends[place]) >= 3]
    return [place for _, place in sorted(found)]


def choose_points(server, places, rnd):
    cells = defaultdict(list)
    points = []

    def cell(place):
        return int(place[0] * 20), int(place[1] * 11)

    def is_free(place, gap):
        row, column = cell(place)
        near = (p for i in range(-2, 3) for j in range(-2, 3) for p in cells[row + i, column + j])
        return all(line_km(place, p) >= gap for p in near)

    def add(place):
        cells[cell(place)].append(place)
        points.append(place)

    for place in junctions(server, places, rnd):
        # The harbor of a ferry can be a junction in the sea.
        if is_free(place, JUNCTION_GAP_KM) and line_km(place, nearest_road(server, place)) < 0.03:
            add(place)
    for place in rnd.sample(places, len(places)):
        if is_free(place, LARGEST_GAP_KM):
            add(place)
    return sorted(points)


def road_tables(server, places):
    """Kilometers and seconds of the fastest routes without ferries. None if there is no road."""
    chunks = range(0, len(places), CHUNK)

    def part(start):
        row, column = start
        starts = places[row : row + CHUNK]
        chosen = starts + places[column : column + CHUNK]
        path = (
            "/table/v1/driving/"
            + ";".join(f"{lon},{lat}" for lat, lon in chosen)
            + "?annotations=distance,duration&exclude=ferry&sources="
            + ";".join(map(str, range(len(starts))))
            + "&destinations="
            + ";".join(map(str, range(len(starts), len(chosen))))
        )
        return ask(server, path)

    starts = [(row, column) for row in chunks for column in chunks]
    answers = in_parallel(part, starts)
    return [join_table(len(places), starts, answers, *what) for what in (("distances", 1000), ("durations", 1))]


def join_table(size, starts, answers, name, unit):
    table = [[None] * size for _ in range(size)]
    for (row, column), answer in zip(starts, answers):
        for i, line in enumerate(answer[name]):
            table[row + i][column : column + len(line)] = [None if value is None else value / unit for value in line]
    # One-way streets make a small difference between the two directions.
    for i in range(size):
        for j in range(i):
            there, back = table[i][j], table[j][i]
            table[i][j] = table[j][i] = None if there is None or back is None else (there + back) / 2
    return table


def neighbors(kilometers, seconds):
    roads = {}
    for i, times in enumerate(seconds):
        near = sorted((time, j) for j, time in enumerate(times) if time is not None and j != i)[:CANDIDATES]
        for n, (direct, j) in enumerate(near):
            limit = direct * SLOWER + SLOWER_SECONDS
            if all(seconds[m][j] is None or time + seconds[m][j] > limit for time, m in near[:n]):
                roads[min(i, j), max(i, j)] = kilometers[i][j], direct
    return roads


class Roads:
    """The same calculation as RoadDistances.kt."""

    def __init__(self, points, roads):
        self.points = points
        self.links = [[] for _ in points]
        for (i, j), (km, seconds) in roads.items():
            self.links[i].append((j, km, seconds))
            self.links[j].append((i, km, seconds))

    def ways_to(self, place):
        near = heapq.nsmallest(NEAR_POINTS, ((line_km(place, p), i) for i, p in enumerate(self.points)))
        nearest = near[0][1]
        for gap, i in near:
            if self.is_same_side(nearest, i):
                km = gap * ROAD_FACTOR
                yield km * 1000 / METERS_PER_SECOND, km, i

    def is_same_side(self, a, b):
        """A point can be near in a straight line, but on the other side of a fjord."""
        limit = line_km(self.points[a], self.points[b]) * ROAD_FACTOR + DETOUR_KM
        done = set()
        queue = [(0, a)]
        while queue:
            km, i = heapq.heappop(queue)
            if i == b:
                return True
            if i in done:
                continue
            done.add(i)
            for j, road_km, _ in self.links[i]:
                if km + road_km <= limit:
                    heapq.heappush(queue, (km + road_km, j))
        return False

    def distances_from(self, start):
        fastest = {}
        queue = list(self.ways_to(start))
        heapq.heapify(queue)
        while queue:
            seconds, km, i = heapq.heappop(queue)
            if i in fastest:
                continue
            fastest[i] = seconds, km
            for j, road_km, road_seconds in self.links[i]:
                if j not in fastest:
                    heapq.heappush(queue, (seconds + road_seconds, km + road_km, j))

        def distance_to(place):
            line = line_km(start, place)
            ways = [(seconds + fastest[i][0], km + fastest[i][1]) for seconds, km, i in self.ways_to(place) if i in fastest]
            guess = line * ROAD_FACTOR
            if not ways:
                return guess
            road = max(line, min(ways)[1])
            # The points are too far apart for short distances, but they know the way around a fjord.
            if line >= LONG_KM or road > guess + DETOUR_KM:
                return road
            return guess + (road - guess) * line / LONG_KM

        return distance_to


def report(name, errors):
    errors = sorted(errors)
    part = [errors[int(len(errors) * p)] for p in (0.05, 0.25, 0.5, 0.75, 0.95)]
    good = sum(abs(e) <= 0.1 for e in errors) / len(errors)
    print(f"{name:24}{len(errors):7} {good:7.0%}   " + " ".join(f"{e:+5.0%}" for e in part))


def measure(server, points, roads, places):
    """Compares the result with real routes between places that had no part in the choice of points."""
    kilometers, _ = road_tables(server, places)
    model = Roads(points, roads)
    rows = []
    for i, place in enumerate(places):
        distance_to = model.distances_from(place)
        for j in range(i):
            if kilometers[i][j]:
                rows.append((line_km(place, places[j]), kilometers[i][j], distance_to(places[j])))
    print(f"{'':24}{'routes':>7} {'<=10%':>7}   error at 5, 25, 50, 75 and 95 percent")
    for low, high in ((2, 15), (15, 50), (2, 50), (50, 150), (150, 999), (50, 999)):
        chosen = [row for row in rows if low <= row[0] < high]
        report(f"{low}-{high} km, line x {ROAD_FACTOR}", [line * ROAD_FACTOR / road - 1 for line, road, _ in chosen])
        report(f"{low}-{high} km, points", [guess / road - 1 for _, road, guess in chosen])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--server", required=True)
    parser.add_argument("--date", required=True)
    parser.add_argument("--output", required=True)
    options = parser.parse_args()
    server = options.server
    rnd = random.Random(1)

    ask(server, "/nearest/v1/driving/12.568,55.676", seconds=60)
    places = on_roads(server, grid())
    points = choose_points(server, places, rnd)
    roads = neighbors(*road_tables(server, points))
    print(f"{len(points)} points and {len(roads)} roads between neighbors.")

    content = {
        "source": "https://www.openstreetmap.org/copyright",
        "license": "https://opendatacommons.org/licenses/odbl/1-0/",
        "date": options.date,
        "points": [value for point in points for value in point],
        "roads": [value for (i, j), (km, s) in sorted(roads.items()) for value in (i, j, round(km * 10), round(s / 10))],
    }
    with open(options.output, "w", encoding="utf-8") as file:
        json.dump(content, file, separators=(",", ":"))
        file.write("\n")

    anywhere = [(rnd.uniform(SOUTH, NORTH), rnd.uniform(WEST, EAST)) for _ in range(10 * TEST_PLACES)]
    measure(server, points, roads, rnd.sample(on_roads(server, anywhere), TEST_PLACES))


if __name__ == "__main__":
    main()
