package complexity;

import core.Create;
import core.Dispose;
import core.Element;
import core.Process;

import java.util.ArrayList;
import java.util.List;

// мережі масового обслуговування для оцінки складності алгоритму імітації
public final class Networks {
    public static final double ARRIVAL_MEAN = 1.0; // інтервал між надходженнями exp(1)
    public static final double SERVICE_MEAN = 0.5; // обслуговування в кожній СМО exp(0.5), завантаження 0.5

    private Networks() {
    }

    // N послідовно з'єднаних одноканальних СМО з необмеженими чергами:
    // CREATOR -> SMO_1 -> SMO_2 -> ... -> SMO_N -> DISPOSE
    // подій у моделі N + 1: надходження в генераторі та завершення обслуговування в кожній СМО
    public static List<Element> buildSequential(int n) {
        if (n < 1) {
            throw new IllegalArgumentException("кількість СМО має бути >= 1, а не " + n);
        }
        List<Element> elements = new ArrayList<>(n + 2);

        Create creator = new Create(ARRIVAL_MEAN);
        creator.setName("CREATOR");
        creator.setDistribution("exp");
        elements.add(creator);

        Element previous = creator;
        for (int i = 1; i <= n; i++) {
            Process smo = new Process(SERVICE_MEAN);
            smo.setName("SMO_" + i);
            smo.setDistribution("exp");
            // при збігу моментів спершу обробляється дальша СМО: вона звільняє канал
            // до того, як попередня СМО передасть їй заявку (генератор має пріоритет 0)
            smo.setEventPriority(i);
            previous.setNextElement(smo);
            elements.add(smo);
            previous = smo;
        }

        Dispose dispose = new Dispose();
        previous.setNextElement(dispose);
        elements.add(dispose);
        return elements;
    }

    // N одноканальних СМО з розгалуженням маршруту вперед: після SMO_i заявка з ймовірністю 1/K
    // переходить в одну з SMO_{i+1}, ..., SMO_{i+K}; переходи за межі SMO_N ведуть у DISPOSE
    // CREATOR -> SMO_1, далі перескоки; при K = 1 це та сама послідовна мережа, що й buildSequential
    // подій у моделі так само N + 1, змінюється лише кількість проходжень СМО однією заявкою
    public static List<Element> buildBranched(int n, int k) {
        if (n < 1) {
            throw new IllegalArgumentException("кількість СМО має бути >= 1, а не " + n);
        }
        if (k < 1) {
            throw new IllegalArgumentException("кількість маршрутів має бути >= 1, а не " + k);
        }
        List<Element> elements = new ArrayList<>(n + 2);

        Create creator = new Create(ARRIVAL_MEAN);
        creator.setName("CREATOR");
        creator.setDistribution("exp");
        elements.add(creator);

        List<Process> smos = new ArrayList<>(n);
        for (int i = 1; i <= n; i++) {
            Process smo = new Process(SERVICE_MEAN);
            smo.setName("SMO_" + i);
            smo.setDistribution("exp");
            smo.setEventPriority(i); // як у послідовній мережі: дальша СМО має вищий пріоритет
            smos.add(smo);
            elements.add(smo);
        }
        Dispose dispose = new Dispose();
        elements.add(dispose);

        creator.setNextElement(smos.get(0)); // усі заявки надходять у SMO_1
        double p = 1.0 / k;
        for (int i = 1; i <= n; i++) {
            Process smo = smos.get(i - 1);
            double exitProbability = 0; // маршрути за межі SMO_N зливаються в один маршрут у DISPOSE
            for (int step = 1; step <= k; step++) {
                int target = i + step;
                if (target <= n) {
                    smo.addNextElement(smos.get(target - 1), p);
                } else {
                    exitProbability += p;
                }
            }
            if (exitProbability > 0) {
                smo.addNextElement(dispose, exitProbability);
            }
        }
        return elements;
    }
}
