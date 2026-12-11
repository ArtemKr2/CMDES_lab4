package complexity;

import common.FunRand;
import core.Element;
import core.Model;
import core.Process;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class Main {

    public static void main(String[] args) {
        sequentialDemo();
        // sequentialBenchmark(); // результати завдань 2-3 вже збережено в results/sequential.csv
        // branchedBenchmark(); // результати завдання 4 вже збережено в results/branched_K*.csv
        fastCheck();
        fastBenchmark();
    }

    // завдання 1
    private static void sequentialDemo() {
        int n = 5;
        double time = 10000.0;
        System.out.println("=== Task 1: sequential network, N = " + n + " (events in model N + 1 = " + (n + 1)
                + "), time = " + time + ", seed = 1");

        List<Element> elements = Networks.buildSequential(n);
        Model model = new Model(elements);
        model.setPrintProtocol(false);
        FunRand.setSeed(1);
        model.simulate(time);

        // кожна заявка або вийшла з мережі, або ще в одній із СМО
        int created = elements.get(0).getQuantity();
        int left = elements.get(elements.size() - 1).getQuantity();
        int inNetwork = 0;
        double t = model.getTcurr(); // момент, до якого модель дорахувала статистику
        double meanInNetwork = 0; // середня кількість заявок у мережі (у чергах і на обслуговуванні)
        for (Element e : elements) {
            if (e instanceof Process p) {
                inNetwork += p.getJobsCount();
                meanInNetwork += p.getMeanQueueLength(t) + p.getMeanBusyChannels(t);
            }
        }
        double meanTime = meanInNetwork * t / created;
        System.out.println("mean time in network by statistics = " + meanTime);
        System.out.println("mean time in one SMO = " + meanTime / n);

        System.out.println("\nbalance: created " + created + " = left " + left + " + in network " + inNetwork);
    }

    // завдання 2 і 3: час виконання та теоретична кількість операцій для N = 100..1000
    private static void sequentialBenchmark() {
        System.out.println("\n=== Tasks 2-3: sequential network, warm-up " + Benchmark.WARMUP_PER_SMO + " * N, "
                + Benchmark.MEASUREMENTS + " measurements of T = " + Benchmark.MEASURE_TIME + " each, C = "
                + Benchmark.EVENT_CONST);

        // розігрів JVM перед першим заміром (результат не використовується)
        Benchmark.measure(100, Networks.buildSequential(100));

        List<Benchmark.Measurement> rows = new ArrayList<>();
        List<Long> theory = new ArrayList<>();
        List<Double> events = new ArrayList<>();
        for (int n = 100; n <= 1000; n += 100) {
            rows.add(Benchmark.measure(n, Networks.buildSequential(n)));
            theory.add(Benchmark.theoryOpsSequential(n));
            events.add((n + 1) * Benchmark.MEASURE_TIME);
        }
        long[] theoryOps = theory.stream().mapToLong(Long::longValue).toArray();
        double[] theoryEvents = events.stream().mapToDouble(Double::doubleValue).toArray();
        Benchmark.printAndSave(rows, theoryEvents, theoryOps, Path.of("results", "sequential.csv"));
    }

    // завдання 4: те саме для мережі з розгалуженням маршруту вперед на K = 1, 2, 4 маршрути;
    // K = 1 - послідовна мережа, виміряна в тому самому запуску для порівняння
    private static void branchedBenchmark() {
        System.out.println("\n=== Task 4: branched network, warm-up " + Benchmark.WARMUP_PER_SMO + " * N, "
                + Benchmark.MEASUREMENTS + " measurements of T = " + Benchmark.MEASURE_TIME + " each, C = "
                + Benchmark.EVENT_CONST);

        // розігрів JVM перед першим заміром (результат не використовується)
        Benchmark.measure(100, Networks.buildBranched(100, 2));

        for (int k : new int[]{1, 2, 4}) {
            System.out.println("\n--- K = " + k + " (routes forward from each SMO, probability 1/" + k + " each)");
            List<Benchmark.Measurement> rows = new ArrayList<>();
            List<Long> theory = new ArrayList<>();
            List<Double> events = new ArrayList<>();
            for (int n = 100; n <= 1000; n += 100) {
                rows.add(Benchmark.measure(n, Networks.buildBranched(n, k)));
                theory.add(Benchmark.theoryOpsBranched(n, k));
                events.add(Benchmark.theoryEventsBranched(n, k));
            }
            long[] theoryOps = theory.stream().mapToLong(Long::longValue).toArray();
            double[] theoryEvents = events.stream().mapToDouble(Double::doubleValue).toArray();
            Benchmark.printAndSave(rows, theoryEvents, theoryOps, Path.of("results", "branched_K" + k + ".csv"));
        }
    }

    // перевірка покращеного алгоритму: та сама мережа з N = 5, що й у завданні 1, той самий seed;
    // події мають оброблятися в тому самому порядку, тому кількості мають збігтися точно,
    // а середні черги і завантаження - з точністю до похибки округлення
    private static void fastCheck() {
        int n = 5;
        double time = 10000.0;
        System.out.println("\n=== Check: old and improved algorithms, N = " + n + ", time = " + time + ", seed = 1");

        List<Element> oldElements = Networks.buildSequential(n);
        Model oldModel = new Model(oldElements);
        oldModel.setPrintProtocol(false);
        oldModel.setPrintResult(false);
        FunRand.setSeed(1);
        oldModel.simulate(time);

        List<fastcore.Element> fastElements = FastNetworks.buildSequential(n);
        fastcore.Model fastModel = new fastcore.Model(fastElements);
        fastModel.setPrintProtocol(false);
        fastModel.setPrintResult(false);
        FunRand.setSeed(1);
        fastModel.simulate(time);

        boolean same = oldModel.getEventCount() == fastModel.getEventCount();
        System.out.println("events: old = " + oldModel.getEventCount() + ", improved = " + fastModel.getEventCount());
        double t = oldModel.getTcurr();
        for (int i = 0; i < oldElements.size(); i++) {
            Element o = oldElements.get(i);
            fastcore.Element f = fastElements.get(i);
            same &= o.getQuantity() == f.getQuantity();
            String line = String.format(Locale.US, "%-8s quantity: old = %d, improved = %d",
                    o.getName(), o.getQuantity(), f.getQuantity());
            if (o instanceof Process op && f instanceof fastcore.Process fp) {
                double q1 = op.getMeanQueueLength(t), q2 = fp.getMeanQueueLength(t);
                double l1 = op.getMeanLoad(t), l2 = fp.getMeanLoad(t);
                same &= Math.abs(q1 - q2) < 1e-9 && Math.abs(l1 - l2) < 1e-9;
                line += String.format(Locale.US, "; mean queue: %.10f / %.10f; load: %.10f / %.10f", q1, q2, l1, l2);
            }
            System.out.println(line);
        }
        System.out.println(same ? "results are the same" : "RESULTS DIFFER");
    }

    // покращений алгоритм: та сама послідовна мережа і та сама методика, що й у завданнях 2-3
    private static void fastBenchmark() {
        System.out.println("\n=== Improved algorithm (fastcore): sequential network, warm-up " + Benchmark.WARMUP_PER_SMO
                + " * N, " + Benchmark.MEASUREMENTS + " measurements of T = " + Benchmark.MEASURE_TIME + " each");

        // розігрів JVM перед першим заміром (результат не використовується)
        Benchmark.measureFast(100, FastNetworks.buildSequential(100));

        List<Benchmark.Measurement> rows = new ArrayList<>();
        List<Long> theory = new ArrayList<>();
        List<Double> events = new ArrayList<>();
        for (int n = 100; n <= 1000; n += 100) {
            rows.add(Benchmark.measureFast(n, FastNetworks.buildSequential(n)));
            theory.add(Benchmark.theoryOpsFast(n));
            events.add((n + 1) * Benchmark.MEASURE_TIME);
        }
        long[] theoryOps = theory.stream().mapToLong(Long::longValue).toArray();
        double[] theoryEvents = events.stream().mapToDouble(Double::doubleValue).toArray();
        Benchmark.printAndSave(rows, theoryEvents, theoryOps, Path.of("results", "fast_sequential.csv"));
    }
}
