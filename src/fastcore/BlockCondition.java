package fastcore;

// умова блокування маршруту B(S, t) для заявки в момент t
// Стан моделі S доступний через елементи, які захоплює лямбда при створенні умови
@FunctionalInterface
public interface BlockCondition {
    boolean isBlocked(Job job, double tcurr);
}
