package complexity;

import common.FunRand;
import core.Element;
import core.Model;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

// експериментальна і теоретична оцінка складності алгоритму імітації
public final class Benchmark {
    public static final double MEASURE_TIME = 500.0;  // T: модельний час одного заміру
    public static final int MEASUREMENTS = 5;         // кількість замірів для усереднення
    public static final double WARMUP_PER_SMO = 3.0;  // розігрів 3N: заявка проходить одну СМО в середньому за 1 (0.5 / (1 - 0.5))
    public static final int EVENT_CONST = 60;         // C: операцій на обробку самої події (не залежить від N)

    private Benchmark() {
    }

    // результат замірів для однієї мережі
    public record Measurement(int n, double eventsPerRun, double meanMs) {
        // кількість подій у моделі: генератор + N СМО
        public int eventsInModel() {
            return n + 1;
        }

        // середній час обробки однієї події, мкс
        public double usPerEvent() {
            return meanMs * 1000.0 / eventsPerRun;
        }
    }

    // розігрів (без заміру), потім MEASUREMENTS замірів по MEASURE_TIME модельного часу на тій самій моделі
    public static Measurement measure(int n, List<Element> elements) {
        Model model = new Model(elements);
        model.setPrintProtocol(false);
        model.setPrintResult(false);
        FunRand.setSeed(1);

        double end = WARMUP_PER_SMO * n; // мережа заповнюється заявками до кінця ланцюжка
        model.simulate(end);

        long totalNs = 0;
        long totalEvents = 0;
        for (int i = 0; i < MEASUREMENTS; i++) {
            end += MEASURE_TIME; // simulate продовжує з моменту, де зупинився, до моменту end
            int eventsBefore = model.getEventCount();
            long start = System.nanoTime();
            model.simulate(end);
            totalNs += System.nanoTime() - start;
            totalEvents += model.getEventCount() - eventsBefore;
        }
        return new Measurement(n, (double) totalEvents / MEASUREMENTS, totalNs / 1e6 / MEASUREMENTS);
    }

    // те саме вимірювання для покращеного алгоритму (пакет fastcore): розігрів і MEASUREMENTS замірів
    public static Measurement measureFast(int n, List<fastcore.Element> elements) {
        fastcore.Model model = new fastcore.Model(elements);
        model.setPrintProtocol(false);
        model.setPrintResult(false);
        FunRand.setSeed(1);

        double end = WARMUP_PER_SMO * n;
        model.simulate(end);

        long totalNs = 0;
        long totalEvents = 0;
        for (int i = 0; i < MEASUREMENTS; i++) {
            end += MEASURE_TIME;
            int eventsBefore = model.getEventCount();
            long start = System.nanoTime();
            model.simulate(end);
            totalNs += System.nanoTime() - start;
            totalEvents += model.getEventCount() - eventsBefore;
        }
        return new Measurement(n, (double) totalEvents / MEASUREMENTS, totalNs / 1e6 / MEASUREMENTS);
    }

    // оцінка кількості операцій для покращеного алгоритму: подій (N + 1) * T, на кожну подію
    // зняття з купи і два додавання в купу (по log2 від кількості записів, не більше N + 2) і C на обробку події
    public static long theoryOpsFast(int n) {
        long events = (long) (n + 1) * (long) MEASURE_TIME;
        double opsPerEvent = 3 * (Math.log(n + 2) / Math.log(2)) + EVENT_CONST;
        return Math.round(events * opsPerEvent);
    }

    // теоретична кількість операцій для послідовної мережі за відрізок MEASURE_TIME:
    // подій (N + 1) * T, на кожну подію 5 проходів по списку з N + 2 елементів і C на обробку самої події
    public static long theoryOpsSequential(int n) {
        long events = (long) (n + 1) * (long) MEASURE_TIME;
        long opsPerEvent = 5L * (n + 2) + EVENT_CONST;
        return events * opsPerEvent;
    }

    // сума коефіцієнтів передачі e_1 + ... + e_N для мережі з розгалуженням вперед на K маршрутів;
    // e_i - середня кількість разів, що заявка проходить через SMO_i
    // e_i = p_0i + сума p_ji * e_j, тут p_01 = 1, p_ji = 1/K для K попередніх СМО, тому
    // e_1 = 1, e_i = (e_{i-K} + ... + e_{i-1}) / K; маршрути лише вперед, тож вистачає одного проходу
    public static double sumTransferCoefficients(int n, int k) {
        double[] e = new double[n + 1];
        e[1] = 1.0;
        double sum = 1.0; // скільки разів у середньому заявка проходить СМО за весь час у мережі
        for (int i = 2; i <= n; i++) {
            double in = 0; // частка заявок, що приходить у SMO_i з K попередніх СМО
            for (int j = Math.max(1, i - k); j < i; j++) {
                in += e[j];
            }
            e[i] = in / k;
            sum += e[i];
        }
        return sum;
    }

    // очікувана кількість подій за відрізок MEASURE_TIME: за час T генератор створює lambda * T заявок,
    // кожна дає 1 подію в генераторі та e_1 + ... + e_N подій у СМО
    public static double theoryEventsBranched(int n, int k) {
        double lambda = 1.0 / Networks.ARRIVAL_MEAN;
        return lambda * MEASURE_TIME * (1 + sumTransferCoefficients(n, k));
    }

    // теоретична кількість операцій для мережі з розгалуженням: вартість події та сама, що й у послідовній
    // мережі (5 проходів по списку з N + 2 елементів і C), змінюється лише кількість подій;
    // при K = 1 дає те саме, що theoryOpsSequential
    public static long theoryOpsBranched(int n, int k) {
        double opsPerEvent = 5.0 * (n + 2) + EVENT_CONST;
        return Math.round(theoryEventsBranched(n, k) * opsPerEvent);
    }

    // таблиця в консоль і той самий набір даних у CSV; theoryEvents - очікувана кількість подій за замір
    public static void printAndSave(List<Measurement> rows, double[] theoryEvents, long[] theoryOps, Path csv) {
        System.out.printf("%6s %8s %14s %14s %12s %14s %16s%n",
                "N", "N+1", "events/run", "theory events", "mean, ms", "us/event", "theory ops");
        for (int i = 0; i < rows.size(); i++) {
            Measurement m = rows.get(i);
            System.out.printf(Locale.US, "%6d %8d %14.1f %14.1f %12.3f %14.4f %16d%n",
                    m.n(), m.eventsInModel(), m.eventsPerRun(), theoryEvents[i], m.meanMs(), m.usPerEvent(),
                    theoryOps[i]);
        }

        try {
            if (csv.getParent() != null) {
                Files.createDirectories(csv.getParent());
            }
            try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(csv))) {
                out.println("N,events_in_model,events_per_run,theory_events,mean_ms,us_per_event,theory_ops");
                for (int i = 0; i < rows.size(); i++) {
                    Measurement m = rows.get(i);
                    out.printf(Locale.US, "%d,%d,%.1f,%.1f,%.4f,%.6f,%d%n",
                            m.n(), m.eventsInModel(), m.eventsPerRun(), theoryEvents[i], m.meanMs(),
                            m.usPerEvent(), theoryOps[i]);
                }
            }
            System.out.println("saved to " + csv.toAbsolutePath());
        } catch (IOException e) {
            System.out.println("cannot write " + csv + ": " + e.getMessage());
        }
    }
}
