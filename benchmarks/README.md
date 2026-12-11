# Benchmarks: faktur4j and Mustang

These benchmarks set faktur4j side by side with [Mustang](https://www.mustangproject.org) (mustangproject), the established Java library for ZUGFeRD and Factur-X, on the tasks that both libraries offer. They are built with [JMH](https://github.com/openjdk/jmh).

This directory is a Gradle build of its own. It is the only place in the repository that depends on Mustang, it uses the released Mustang jars through their public API only, and the library build neither includes it nor can depend on it. See the clean-room rule in [CONTRIBUTING.md](../CONTRIBUTING.md).

## Results in short

The full report is in [RESULTS.md](RESULTS.md). Measured with Mustang 2.26.0 on JDK 21, an invoice with 10 lines, for the four tasks in which both libraries do the same work:

| Task | faktur4j | Mustang | faktur4j is faster by | faktur4j allocates less by |
|---|---:|---:|---:|---:|
| Write CII XML, with totals | 65 µs | 474 µs | 7 times | 2 times |
| Read CII XML | 144 µs | 18.9 ms | 131 times | 187 times |
| Write a hybrid PDF | 1.4 ms | 15.8 ms | 11 times | 10 times |
| Read a hybrid PDF | 0.35 ms | 20.5 ms | 58 times | 78 times |

For the first call in a new JVM (cold start), faktur4j is between 1.5 and 21 times faster in these tasks. The closest result is the first hybrid PDF: 0.49 s against 0.73 s.

Memory, measured in three ways for the same four tasks:

| | faktur4j | Mustang |
|---|---:|---:|
| Allocated per call (10 lines) | 0.2 to 0.9 MB | 0.5 to 33 MB |
| Smallest heap the task runs in (10 lines) | 2 to 11 MB | 11 to 19 MB |
| Heap kept after the calls | 2.5 to 10 MB | 9 to 17 MB |
| Classes loaded | 1100 to 2700 | 1900 to 3100 |

The smallest heap of faktur4j is 1.7 to 5.5 times below that of Mustang, depending on the task. That gap is much smaller than the gap in allocation: most of what Mustang allocates is garbage that the collector frees again at once, which costs time more than it costs heap.

### Validation and rendering: not the same work

Both libraries validate an invoice and render it as PDF, and both tasks are measured, but the two libraries do different work in them. The times below show what each costs; they are no measure of which library does the same job faster, and so they carry no factor.

| Task | faktur4j does | Mustang does | faktur4j | Mustang |
|---|---|---|---:|---:|
| Validate CII XML | reads the invoice and checks its own implementation of the EN16931 rules in Java | checks the XML schema and the official Schematron rules (with Saxon), and checks of its own | 149 µs | 57.4 ms |
| Render the invoice as PDF | draws a fixed A4 layout with PDFBox | transforms the XML to XSL-FO and renders it with Apache FOP | 6.3 ms | 930 ms |

For these two tasks the smallest heap is 5 to 9 MB for faktur4j and 35 to 55 MB for Mustang (10 lines).

faktur4j was not slower and did not need more memory in any measurement. Read the next section before quoting a number.

## What the numbers do not say

- **Validation is not the same check.** Mustang validates the XML against the XML schema and the official Schematron rules and adds checks of its own. faktur4j reads the invoice and checks its own implementation of the EN16931 rules in Java; it has no schema or Schematron validation. Mustang does more work here, and the factor says nothing about which result is more complete. In the faktur4j project, the official KoSIT validator plays that role in CI.
- **Rendering is not the same picture.** faktur4j draws a fixed A4 layout with PDFBox. Mustang transforms the XML to XSL-FO and renders it with Apache FOP, which is more flexible and costs more.
- **One invoice shape.** The invoice has a seller, a buyer, bank details and plain lines with two VAT rates. Allowances, charges, attachments and other profiles are not measured.
- **The files to read were written by faktur4j.** The tests prove that Mustang reads and accepts them and finds the same values, but they are not a sample of invoices found in the wild.
- **One thread, one machine.** The published numbers come from a cloud virtual machine with 4 processors. Absolute times will differ on other hardware; the factors are large enough that their direction should not.
- **Cold start is measured on a class path that holds both libraries.** Mustang brings Saxon, and JAXP then gives Saxon to faktur4j as well when it writes the PDF metadata. On its own class path, the first hybrid PDF of faktur4j takes about 0.3 s, not 0.5 s. Mustang is not affected the other way round.
- **The memory numbers share the class path too.** With Saxon on the class path, faktur4j loads it for the PDF metadata, so its numbers for writing a hybrid PDF are higher here than on its own class path.
- **Small heaps are a measurement, not a recommendation.** The smallest heap is found with the serial collector and makes the collector work all the time. A real service needs room above it.
- **Both libraries share much of the PDF work.** Both use Apache PDFBox 3.0.8, so reading and saving the PDF itself costs the same for both. The difference comes from what happens around it.

## What is measured

Each benchmark class has a `faktur4j` and a `mustang` method that do the same task. The task itself is in `Faktur4jOperations` and `MustangOperations`, one short method each, written the way the documentation of each library shows it.

| Benchmark | Input | Output | Lines |
|---|---|---|---|
| `WriteCiiBenchmark` | the invoice in the library's model, without totals | CII XML, EN 16931 profile | 1, 10, 100, 1000 |
| `ReadCiiBenchmark` | CII XML | the invoice in the library's model | 1, 10, 100, 1000 |
| `ValidateCiiBenchmark` | CII XML | the validation result | 1, 10, 100, 1000 |
| `WriteHybridPdfBenchmark` | the invoice in the model and a PDF/A-3 file | the hybrid PDF | 10, 100 |
| `ReadHybridPdfBenchmark` | a hybrid PDF | the invoice in the library's model | 10, 100 |
| `RenderPdfBenchmark` | CII XML | the visible invoice as PDF | 10, 100 |

Two series are measured:

- **Warmed up:** the average time and the allocated memory of one call after the JIT compiler has done its work. This is what a server or a batch job sees. Calls per second on one thread are 1 divided by the time.
- **Cold start:** the time of the very first call in a new JVM, averaged over 10 JVM starts. It includes loading the classes and, for Mustang, compiling its stylesheets. This is what a command line call sees.

Memory is measured by a second program, because JMH only tells how much a call allocates, not how much has to fit into the heap at one time. For every task, a new JVM with the serial collector does the task 10 times:

- **Smallest heap:** the smallest `-Xmx` with which the JVM completes the calls, found by trying. This is the peak of what the task needs at one time, and it decides the size of a container or function.
- **Kept after the calls:** the heap still in use after a full collection, the memory outside the heap for classes and compiled code, and the number of loaded classes, in a JVM with plenty of heap. This is what stays occupied between calls in a server. A JVM with plenty of heap keeps caches that it gives up under pressure, so this number can lie above the smallest heap.

## How the comparison is kept fair

- **The same invoice.** `Scenario` holds every value once; `Faktur4jInvoices` and `MustangInvoices` build the two models from it.
- **The same bytes.** The files to read are written once before the first measurement. Both libraries get the very same XML and PDF.
- **Proven, not assumed.** `EquivalenceTest` runs the measured methods and checks that both libraries produce the same totals, read the same values, accept the same valid invoice, refuse the same broken one and read each other's hybrid PDFs.
- **Public API, default settings.** Mustang is used through its documented classes, with a new object per call as its documentation does. No internals are called and nothing is tuned for either side.
- **The same JVM.** Every measurement runs in its own JVM with the same fixed heap of 1 GB. Building the invoice model is not part of any measurement, and a JVM builds only the model of the library it measures, so that no class of the other library is loaded in it.
- **Enough calls.** Validating and rendering take Mustang about a second per call. These two benchmarks get 10 warm-up and 10 measured iterations of 2 seconds per JVM instead of 3 and 5, so that the JIT compiler has finished before the measurement and enough calls are measured. The faktur4j side of them gets the same.
- **No log output.** Mustang logs through SLF4J; no backend is installed, so neither library spends time writing logs.

## Running

The build needs the same JDK as the library build (17 or newer).

```shell
./gradlew -p benchmarks test                     # proves that both libraries do the same work
./gradlew -p benchmarks jmh                      # the full run, about 45 minutes
./gradlew -p benchmarks jmh -Pmode=quick         # about 6 minutes, wide error margins
./gradlew -p benchmarks jmh -Pmode=smoke         # only proves that every benchmark runs
./gradlew -p benchmarks jmh -Ppattern=ReadCii    # only the benchmarks whose name matches
./gradlew -p benchmarks memory                   # smallest heap and kept memory, about 15 minutes
./gradlew -p benchmarks memory -Pmode=smoke      # only proves that the memory measurement runs
```

The report is written to `benchmarks/build/results/report.md`, next to the raw JMH results as JSON and the input files; the memory report is `benchmarks/build/results/memory/memory.md`. Close other programs for a full run. To publish new numbers, copy the reports of full runs into [RESULTS.md](RESULTS.md).

CI runs the tests and the smoke modes on every pull request, so that the benchmarks keep working. It does not publish numbers: shared CI runners are too noisy for that.

To measure another Mustang release, change `mustangVersion` in [`build.gradle.kts`](build.gradle.kts).
