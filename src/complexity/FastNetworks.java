package complexity;

import fastcore.Create;
import fastcore.Dispose;
import fastcore.Element;
import fastcore.Process;

import java.util.ArrayList;
import java.util.List;

// та сама послідовна мережа, що й Networks.buildSequential, але з класів пакета fastcore (покращений алгоритм)
public final class FastNetworks {
    private FastNetworks() {
    }

    public static List<Element> buildSequential(int n) {
        if (n < 1) {
            throw new IllegalArgumentException("кількість СМО має бути >= 1, а не " + n);
        }
        List<Element> elements = new ArrayList<>(n + 2);

        Create creator = new Create(Networks.ARRIVAL_MEAN);
        creator.setName("CREATOR");
        creator.setDistribution("exp");
        elements.add(creator);

        Element previous = creator;
        for (int i = 1; i <= n; i++) {
            Process smo = new Process(Networks.SERVICE_MEAN);
            smo.setName("SMO_" + i);
            smo.setDistribution("exp");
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
}
