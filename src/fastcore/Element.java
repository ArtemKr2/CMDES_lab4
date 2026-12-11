package fastcore;

import common.ExceptionInvalidTimeDelay;
import common.FunRand;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class Element {
    private String name;
    private double tnext;
    private double delayMean, delayDev;
    private String distribution;
    private int quantity;
    private int state;
    private final List<Route> routes = new ArrayList<>(); // маршрути до наступних елементів
    private int lost; // заявки, для яких усі маршрути виявились заблокованими
    private int eventPriority; // пріоритет події при збігу моментів часу (більше значення - раніше)
    private static int nextId = 0;
    private int id;
    private Model model; // модель, у якій працює елемент: з неї береться поточний час, у її купу кладуться події
    private int index; // позиція елемента в списку моделі (для порядку одночасних подій)
    private long version; // зростає при кожній зміні tnext, щоб модель відрізняла застарілі записи в купі

    public Element() {
        this(1.0);
    }

    public Element(double delay) {
        this("element" + nextId, delay);
    }

    public Element(String nameOfElement, double delay) {
        name = nameOfElement;
        tnext = Double.MAX_VALUE;
        delayMean = delay;
        distribution = "";
        state = 0;
        eventPriority = 0;
        id = nextId;
        nextId++;
    }

    // генерує часову затримку за заданим законом розподілу
    public double getDelay() {
        return generateDelay(distribution, delayMean, delayDev);
    }

    // генерує часову затримку за вказаним законом розподілу з вказаними параметрами
    protected double generateDelay(String distribution, double delayMean, double delayDev) {
        double delay;
        try {
            delay = switch (distribution.toLowerCase()) {
                case "exp" -> FunRand.exp(delayMean);
                case "norm" -> // delayMean - середнє, delayDev - стандартне відхилення
                        FunRand.norm(delayMean, delayDev);
                case "unif" -> // delayMean - середнє, delayDev - півширена інтервалу [mean - dev, mean + dev]
                        FunRand.unif(delayMean - delayDev, delayMean + delayDev);
                case "erlang" -> { // delayMean - середнє, delayDev - порядок k (ціле число >= 1)
                    if (delayDev != Math.floor(delayDev)) {
                        throw new ExceptionInvalidTimeDelay("erlang: порядок k = " + delayDev + " має бути цілим");
                    }
                    yield FunRand.erlang(delayMean, (int) delayDev);
                }
                case "" -> // детермінована затримка
                        delayMean;
                default -> throw new ExceptionInvalidTimeDelay("невідомий закон розподілу \"" + distribution + "\"");
            };
        } catch (ExceptionInvalidTimeDelay ex) {
            throw new ExceptionInvalidTimeDelay(name + ": " + ex.getMessage());
        }

        if (delay < 0) {
            throw new ExceptionInvalidTimeDelay(name + ": від'ємна затримка " + delay);
        }
        return delay;
    }

    // надходження заявки в елемент
    public void inAct(Job job) {

    }

    public void outAct() {
        quantity++;
    }

    // дораховує статистику від останньої зміни стану до моменту t (стан на цьому проміжку не змінювався);
    // елементи зі статистикою викликають його перед кожною зміною стану, модель - один раз наприкінці
    public void updateStatistics(double t) {

    }

    // модель повідомляє елементу, в якій моделі і під яким номером він працює
    void attach(Model model, int index) {
        this.model = model;
        this.index = index;
    }

    int getIndex() {
        return index;
    }

    long getVersion() {
        return version;
    }

    public void printInfo() {
        System.out.println(name + " state = " + state
                + " quantity = " + quantity
                + " tnext = " + formatTime(tnext));
    }

    public void printResult(double simTime) {
        System.out.println(name + " quantity = " + quantity + routesToString());
    }

    protected static String formatTime(double t) {
        return t == Double.MAX_VALUE ? "-" : String.valueOf(t);
    }

    public double getDelayMean() {
        return delayMean;
    }

    public void setDelayMean(double delayMean) {
        this.delayMean = delayMean;
    }

    public double getDelayDev() {
        return delayDev;
    }

    public void setDelayDev(double delayDev) {
        this.delayDev = delayDev;
    }

    public String getDistribution() {
        return distribution;
    }

    public void setDistribution(String distribution) {
        this.distribution = distribution;
    }

    public int getQuantity() {
        return quantity;
    }

    // поточний час зберігається лише в моделі; до створення моделі він дорівнює 0
    public double getTcurr() {
        return model == null ? 0.0 : model.getTcurr();
    }

    public double getTnext() {
        return tnext;
    }

    // новий момент наступної події одразу потрапляє в купу моделі, попередній запис стає застарілим
    public void setTnext(double tnext) {
        this.tnext = tnext;
        version++;
        if (model != null) {
            model.schedule(this);
        }
    }

    public int getState() {
        return state;
    }

    public void setState(int state) {
        this.state = state;
    }

    // якщо потрібно задати тільки один маршрут
    public void setNextElement(Element nextElement) {
        routes.clear();
        if (nextElement != null) {
            addRoute(new Route(nextElement, 1.0, 0, null));
        }
    }

    // маршрут із заданою ймовірністю (без пріоритету та блокування)
    public void addNextElement(Element nextElement, double probability) {
        addRoute(new Route(nextElement, probability, 0, null));
    }

    // маршрут із заданим пріоритетом та умовою блокування
    public void addNextElement(Element nextElement, int priority, BlockCondition blockCondition) {
        addRoute(new Route(nextElement, 1.0, priority, blockCondition));
    }

    public void addRoute(Route route) {
        routes.add(route);
    }

    // передає заявку наступному елементу за маршрутом, обраним з урахуванням блокування, пріоритету та ймовірностей;
    // якщо маршрутів немає, заявка залишає модель; якщо всі маршрути заблоковані, заявка втрачається
    protected void sendToNext(Job job) {
        if (routes.isEmpty()) {
            return;
        }
        Route route = chooseRoute(job);
        if (route == null) {
            lost++;
            return;
        }
        route.increaseCount();
        route.getNext().inAct(job);
    }

    // 1) відкидаємо заблоковані маршрути, 2) залишаємо маршрути з найвищим пріоритетом,
    // 3) серед них обираємо за ймовірностями (нормованими серед відкритих); null - відкритих маршрутів немає
    private Route chooseRoute(Job job) {
        List<Route> candidates = new ArrayList<>();
        int maxPriority = Integer.MIN_VALUE;
        for (Route r : routes) {
            if (r.isBlocked(job, getTcurr())) {
                continue;
            }
            if (r.getPriority() > maxPriority) {
                maxPriority = r.getPriority();
                candidates.clear();
            }
            if (r.getPriority() == maxPriority) {
                candidates.add(r);
            }
        }

        int n = candidates.size();
        if (n == 0) {
            return null;
        }
        if (n == 1) {
            return candidates.get(0); // випадкове число не генерується, якщо варіант один
        }

        double sum = 0;
        for (Route r : candidates) {
            sum += r.getProbability();
        }
        // якщо всі маршрути відкриті й мають однаковий пріоритет, ймовірності мають давати в сумі 1
        if (n == routes.size() && Math.abs(sum - 1.0) > 1e-9) { // допуск, 0.7+0.2+0.1 != 1.0 дає похибку для double
            throw new IllegalStateException(name + ": сума ймовірностей маршрутів = " + sum + ", а має бути 1");
        }

        double r = FunRand.unif(0.0, 1.0) * sum;
        double cumulative = 0;
        for (Route route : candidates) {
            cumulative += route.getProbability();
            if (r < cumulative) {
                return route;
            }
        }
        return candidates.get(n - 1); // якщо через округлення накопичена сума трохи менша за sum
    }

    // кількість заявок, відправлених кожним маршрутом, та їх частка
    protected String routesToString() {
        StringBuilder sb = new StringBuilder();
        if (routes.size() >= 2) {
            int total = 0;
            for (Route r : routes) {
                total += r.getCount();
            }
            sb.append("\n  routes:");
            for (Route r : routes) {
                double share = total == 0 ? 0.0 : (double) r.getCount() / total;
                sb.append(String.format(Locale.US, "\n    -> %s: p = %.3f, priority = %d, sent = %d (%.4f)",
                        r.getNext().getName(), r.getProbability(), r.getPriority(), r.getCount(), share));
            }
        }
        if (lost > 0) {
            sb.append("\n  lost (all routes blocked) = ").append(lost);
        }
        return sb.toString();
    }

    public List<Route> getRoutes() {
        return routes;
    }

    // кількість заявок, втрачених через те, що всі маршрути були заблоковані
    public int getLost() {
        return lost;
    }

    public int getEventPriority() {
        return eventPriority;
    }

    public void setEventPriority(int eventPriority) {
        this.eventPriority = eventPriority;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
