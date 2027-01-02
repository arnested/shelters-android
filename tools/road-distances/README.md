# Road distances

This folder has the script that makes `car/src/main/assets/roads.json`. The app
for cars uses that file to estimate the distance on the road without a network
connection.

## Make the file

You need Docker, Python 3, curl, and about 3 GB of free space.

```bash
tools/road-distances/make-roads.sh ~/roads
```

The script downloads the newest roads of Denmark from [Geofabrik] to the folder
`~/roads`. It starts the route planner [OSRM] in Docker, and it takes about ten
minutes. If the folder already has the roads, the script uses them again. To get
newer roads, delete the folder first.

Then run the tests, and compare the table that the script prints with the table
on this page:

```bash
./gradlew :data:test :car:testDebugUnitTest
```

If the error is larger than before, find the cause before you commit the file.

## How it works

1. The script finds routes between random places in Denmark. It selects about
   2,000 junctions on the roads that these routes use most.
2. Places that are far from these junctions, for example small islands, get
   extra points.
3. The script asks the route planner for the fastest route between all points.
   It does not use ferries.
4. The file keeps only the roads between neighbors. Two points are not neighbors
   if the way through another point is almost as fast.

The app finds the three nearest points to the car and to the shelter. It does
not use a point on the other side of a fjord. Then it finds the fastest way between
the points, and adds a part for the way to the first point and from the last
point.

The points are too far apart for short distances. That is why the straight line
also counts when the distance is less than 20 km, unless the road makes a large
detour.

## The error

The script compares the estimates with real routes between 160 random places.
These places had no part in the choice of points. The table shows how many
estimates are less than 10 percent wrong. The other method is the straight line
and 30 percent more.

| Straight line | Routes | With this file | Other method |
| --- | --- | --- | --- |
| 2 to 15 km | 135 | 56 % | 44 % |
| 15 to 50 km | 1,067 | 86 % | 59 % |
| 50 to 150 km | 5,063 | 96 % | 58 % |
| More than 150 km | 4,763 | 97 % | 57 % |

## License

The file contains data from © [OpenStreetMap contributors][osm]. It has the
license [ODbL][odbl]. The script does not use data from GeoFA.

[Geofabrik]: https://download.geofabrik.de/europe/denmark.html
[OSRM]: https://project-osrm.org
[osm]: https://www.openstreetmap.org/copyright
[odbl]: https://opendatacommons.org/licenses/odbl/1-0/
