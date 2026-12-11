package fastcore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

// покращений алгоритм імітації: моменти наступних подій зберігаються в купі (список майбутніх подій),
// поточний час зберігається лише в моделі, а статистика накопичується елементами лише при зміні їхнього стану,
// тому на кожній події не переглядається весь список елементів
public class Model {
    private final List<Element> list; // потрібен лише на старті, для дорахування статистики та друку
    private final PriorityQueue<Entry> events; // майбутні події, найближча - на верхівці
    private double tcurr;
    private int eventCount; // кількість виконаних подій
    private boolean printProtocol = true; // друкувати протокол подій
    private boolean printResult = true;

    // запис у купі: елемент і момент його події; version відрізняє актуальний запис від застарілого
    private record Entry(double time, int priority, int index, long version, Element element) {
        boolean isActual() {
            return version == element.getVersion();
        }
    }

    // порядок як у старому алгоритмі: раніший момент, при рівності - вищий пріоритет, далі - раніше у списку
    private static final Comparator<Entry> ORDER = Comparator
            .comparingDouble(Entry::time)
            .thenComparing(Comparator.comparingInt(Entry::priority).reversed())
            .thenComparingInt(Entry::index)
            .thenComparingLong(Entry::version);

    public Model(List<Element> elements) {
        list = new ArrayList<>(elements);
        events = new PriorityQueue<>(Math.max(16, 2 * list.size()), ORDER);
        tcurr = 0.0;
        eventCount = 0;
        Job.resetIds(); // заявки кожної моделі нумеруються з 0
        Job.setPrintType(false);
        for (int i = 0; i < list.size(); i++) {
            list.get(i).attach(this, i); // номер у списку - позиція елемента в цій моделі
        }
        for (Element e : list) {
            schedule(e); // події, задані до створення моделі (наприклад, перша подія Create в момент 0)
        }
    }

    // викликається елементом після зміни моменту наступної події
    void schedule(Element e) {
        if (e.getTnext() != Double.MAX_VALUE) {
            events.add(new Entry(e.getTnext(), e.getEventPriority(), e.getIndex(), e.getVersion(), e));
        }
    }

    // найближчий актуальний запис; застарілі записи відкидаються
    private Entry peekActual() {
        Entry top = events.peek();
        while (top != null && !top.isActual()) {
            events.poll();
            top = events.peek();
        }
        return top;
    }

    public void simulate(double time) {
        while (tcurr < time) {
            Entry next = peekActual();
            if (next == null || next.time() > time) {
                tcurr = time; // подій до time більше немає
                break;
            }
            tcurr = next.time();

            if (printProtocol) {
                System.out.println("\nt = " + tcurr);
            }

            // виконуємо всі події цього моменту в порядку купи (за спаданням пріоритету)
            while ((next = peekActual()) != null && next.time() == tcurr) {
                events.poll();
                Element e = next.element();
                if (printProtocol) {
                    System.out.println("  event in " + e.getName());
                }
                e.outAct();
                eventCount++;
            }
            afterEvents();

            if (printProtocol) {
                printInfo();
            }
        }
        // кожен елемент дораховує статистику від своєї останньої зміни стану до кінця моделювання
        for (Element e : list) {
            e.updateStatistics(tcurr);
        }
        if (printResult) {
            printResult();
        }
    }

    // специфічні дії після виконання всіх подій поточного моменту (наприклад, перестроювання між чергами);
    protected void afterEvents() {
    }

    public void printInfo() {
        for (Element e : list) {
            e.printInfo();
        }
    }

    public void printResult() {
        System.out.println("\n-------------RESULTS-------------");
        System.out.println("simulation time = " + tcurr + ", events = " + eventCount);
        for (Element e : list) {
            e.printResult(tcurr);
        }
    }

    public void setPrintProtocol(boolean printProtocol) {
        this.printProtocol = printProtocol;
    }

    public void setPrintResult(boolean printResult) { this.printResult = printResult; }

    public boolean isPrintProtocol() {
        return printProtocol;
    }

    // друкувати тип заявок у протоколі (для моделей з кількома типами)
    public void setPrintJobTypes(boolean printJobTypes) {
        Job.setPrintType(printJobTypes);
    }

    public double getTcurr() {
        return tcurr;
    }

    public int getEventCount() {
        return eventCount;
    }
}
