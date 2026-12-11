package fastcore;

// маршрут до наступного елемента: ймовірність, пріоритет та умова блокування
public class Route {
    private final Element next;
    private final double probability; // ймовірність вибору серед відкритих маршрутів з однаковим пріоритетом
    private final int priority; // за більшим значенням
    private final BlockCondition blockCondition; // null - маршрут завжди відкритий
    private int count; // кількість заявок, відправлених цим маршрутом

    public Route(Element next, double probability, int priority, BlockCondition blockCondition) {
        if (next == null) {
            throw new IllegalArgumentException("наступний елемент маршруту не може бути null");
        }
        if (!(probability > 0 && probability <= 1)) {
            throw new IllegalArgumentException("ймовірність маршруту має бути в (0, 1], отримано " + probability);
        }
        this.next = next;
        this.probability = probability;
        this.priority = priority;
        this.blockCondition = blockCondition;
    }

    public boolean isBlocked(Job job, double tcurr) {
        return blockCondition != null && blockCondition.isBlocked(job, tcurr);
    }

    void increaseCount() {
        count++;
    }

    public Element getNext() {
        return next;
    }

    public double getProbability() {
        return probability;
    }

    public int getPriority() {
        return priority;
    }

    public int getCount() {
        return count;
    }
}
