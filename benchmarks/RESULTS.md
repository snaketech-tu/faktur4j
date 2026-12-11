# Results

The reports of the full runs on a cloud virtual machine: time and allocation (`./gradlew -p benchmarks jmh`) of 2026-12-04, memory (`./gradlew -p benchmarks memory`) of 2026-12-05. What is measured, and what the numbers do and do not say, is in the [README](README.md).

These runs are older than two changes to the benchmarks: validation and rendering now get 10 warm-up and 10 measured iterations instead of 3 and 5, and a JVM that measures writing builds only the model of its own library. The next full run will narrow the error margins of Mustang's validation and rendering.

- faktur4j from the working tree, Mustang 2.26.0
- JVM: OpenJDK 64-Bit Server VM 21.0.13.1+2-1-24.04.1-Ubuntu, heap fixed at 1 GB, default collector
- Machine: Linux amd64, 4 processors, one benchmark thread

## Warmed up

Average time and allocated memory of one call. "Factor" is Mustang divided by faktur4j: above 1, faktur4j is faster or allocates less.

| Task | Lines | faktur4j | Mustang | Time factor | faktur4j memory | Mustang memory | Memory factor |
|---|---:|---:|---:|---:|---:|---:|---:|
| Write CII XML (with totals) | 1 | 20.2 ± 0.88 µs | 193 ± 28 µs | 9.6 | 76.7 KB | 181 KB | 2.4 |
| Write CII XML (with totals) | 10 | 64.7 ± 5.8 µs | 474 ± 61 µs | 7.3 | 268 KB | 488 KB | 1.8 |
| Write CII XML (with totals) | 100 | 474 ± 41 µs | 2.74 ± 0.29 ms | 5.8 | 1.54 MB | 3.22 MB | 2.1 |
| Write CII XML (with totals) | 1000 | 4.86 ± 0.27 ms | 26.0 ± 2.5 ms | 5.4 | 14.3 MB | 33.9 MB | 2.4 |
| Read CII XML | 1 | 70.9 ± 8.6 µs | 10.2 ± 0.48 ms | 144 | 82.0 KB | 30.5 MB | 382 |
| Read CII XML | 10 | 144 ± 16 µs | 18.9 ± 1.7 ms | 131 | 178 KB | 32.6 MB | 187 |
| Read CII XML | 100 | 1.13 ± 0.10 ms | 96.0 ± 6.0 ms | 85 | 1.09 MB | 54.0 MB | 49 |
| Read CII XML | 1000 | 10.0 ± 0.73 ms | 885 ± 96 ms | 88 | 10.3 MB | 282 MB | 27 |
| Validate CII XML (different depth) | 1 | 72.4 ± 5.1 µs | 34.3 ± 3.9 ms | 474 | 84.2 KB | 43.9 MB | 533 |
| Validate CII XML (different depth) | 10 | 149 ± 15 µs | 57.4 ± 9.0 ms | 385 | 186 KB | 60.7 MB | 335 |
| Validate CII XML (different depth) | 100 | 1.17 ± 0.093 ms | 294 ± 19 ms | 252 | 1.14 MB | 224 MB | 196 |
| Validate CII XML (different depth) | 1000 | 11.2 ± 0.86 ms | 2.84 ± 0.30 s | 253 | 10.8 MB | 1934 MB | 179 |
| Write hybrid PDF | 10 | 1.37 ± 0.14 ms | 15.8 ± 1.9 ms | 11 | 919 KB | 9.41 MB | 10 |
| Write hybrid PDF | 100 | 3.56 ± 0.33 ms | 19.4 ± 2.4 ms | 5.5 | 3.27 MB | 12.9 MB | 3.9 |
| Read hybrid PDF | 10 | 352 ± 57 µs | 20.5 ± 2.1 ms | 58 | 433 KB | 33.1 MB | 78 |
| Read hybrid PDF | 100 | 1.71 ± 0.078 ms | 104 ± 9.8 ms | 61 | 1.89 MB | 55.3 MB | 29 |
| Render invoice as PDF (different layout) | 10 | 6.32 ± 0.82 ms | 930 ± 296 ms | 147 | 3.99 MB | 213 MB | 53 |
| Render invoice as PDF (different layout) | 100 | 10.4 ± 0.85 ms | 1.32 ± 0.19 s | 127 | 7.78 MB | 456 MB | 59 |

## Cold start

Time of the first call in a new JVM, with 10 lines: the average of 10 JVM starts. The start of the JVM itself is not included.

| Task | faktur4j | Mustang | Time factor |
|---|---:|---:|---:|
| Write CII XML (with totals) | 11.4 ± 2.9 ms | 242 ± 52 ms | 21 |
| Read CII XML | 47.2 ± 6.7 ms | 333 ± 45 ms | 7.1 |
| Validate CII XML (different depth) | 67.9 ± 17 ms | 2.62 ± 0.42 s | 39 |
| Write hybrid PDF | 488 ± 71 ms | 729 ± 85 ms | 1.5 |
| Read hybrid PDF | 141 ± 35 ms | 437 ± 90 ms | 3.1 |
| Render invoice as PDF (different layout) | 313 ± 85 ms | 3.86 ± 0.31 s | 12 |

## Memory

Each number comes from a new JVM (OpenJDK 64-Bit Server VM 21.0.13.1+2-1-24.04.1-Ubuntu, serial collector) that does the task 10 times. "Factor" is Mustang divided by faktur4j.

### Smallest heap

The smallest `-Xmx` with which the JVM completes the calls: the peak of what the task needs at one time.

| Task | Lines | faktur4j | Mustang | Factor |
|---|---:|---:|---:|---:|
| Write CII XML (with totals) | 10 | 2 MB | 11 MB | 5.5 |
| Write CII XML (with totals) | 1000 | 9 MB | 19 MB | 2.1 |
| Read CII XML | 10 | 5 MB | 13 MB | 2.6 |
| Read CII XML | 1000 | 11 MB | 61 MB | 5.5 |
| Validate CII XML (different depth) | 10 | 5 MB | 35 MB | 7.0 |
| Validate CII XML (different depth) | 1000 | 13 MB | 95 MB | 7.3 |
| Write hybrid PDF | 10 | 11 MB | 19 MB | 1.7 |
| Write hybrid PDF | 100 | 11 MB | 19 MB | 1.7 |
| Read hybrid PDF | 10 | 5 MB | 13 MB | 2.6 |
| Read hybrid PDF | 100 | 7 MB | 17 MB | 2.4 |
| Render invoice as PDF (different layout) | 10 | 9 MB | 55 MB | 6.1 |
| Render invoice as PDF (different layout) | 100 | 9 MB | 75 MB | 8.3 |

### Kept after the calls

What stays occupied when the calls are done, in a JVM with plenty of heap: the heap in use after a full collection (including the prepared input), the memory outside the heap for classes and compiled code, and the number of loaded classes.

| Task | Lines | faktur4j heap | Mustang heap | Factor | faktur4j outside heap | Mustang outside heap | faktur4j classes | Mustang classes |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Write CII XML (with totals) | 10 | 2.5 MB | 9.1 MB | 3.6 | 3.1 MB | 10.1 MB | 1065 | 1913 |
| Write CII XML (with totals) | 1000 | 3.0 MB | 9.7 MB | 3.3 | 3.8 MB | 10.9 MB | 1065 | 1913 |
| Read CII XML | 10 | 6.2 MB | 9.0 MB | 1.5 | 4.9 MB | 13.6 MB | 1266 | 2171 |
| Read CII XML | 1000 | 7.3 MB | 10.2 MB | 1.4 | 5.4 MB | 14.3 MB | 1266 | 2171 |
| Validate CII XML (different depth) | 10 | 6.7 MB | 30.5 MB | 4.6 | 5.3 MB | 50.9 MB | 1298 | 6058 |
| Validate CII XML (different depth) | 1000 | 7.8 MB | 31.7 MB | 4.0 | 5.9 MB | 52.9 MB | 1300 | 6061 |
| Write hybrid PDF | 10 | 9.8 MB | 16.7 MB | 1.7 | 17.3 MB | 21.2 MB | 2695 | 3065 |
| Write hybrid PDF | 100 | 9.8 MB | 16.7 MB | 1.7 | 17.5 MB | 21.8 MB | 2695 | 3065 |
| Read hybrid PDF | 10 | 6.7 MB | 9.4 MB | 1.4 | 8.2 MB | 16.4 MB | 1662 | 2466 |
| Read hybrid PDF | 100 | 6.6 MB | 9.5 MB | 1.4 | 8.6 MB | 16.9 MB | 1661 | 2466 |
| Render invoice as PDF (different layout) | 10 | 8.0 MB | 18.9 MB | 2.4 | 12.2 MB | 65.6 MB | 2044 | 6214 |
| Render invoice as PDF (different layout) | 100 | 8.1 MB | 21.0 MB | 2.6 | 13.1 MB | 67.5 MB | 2044 | 6225 |
