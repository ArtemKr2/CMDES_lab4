package fastcore;

import java.util.Map;
import java.util.TreeMap;

public class Dispose extends Element {
    private double totalTimeInSystem; // сума часу перебування в системі всіх заявок, що вийшли
    // статистика за типом при надходженні (initialType): заявка, що змінила тип, рахується як свій початковий тип
    private final Map<Integer, Double> timeByType = new TreeMap<>(); // тип -> сума часу в системі
    private final Map<Integer, Integer> countByType = new TreeMap<>(); // тип -> кількість заявок
    private final IntervalStat arrivalIntervals = new IntervalStat(); // інтервали між надходженнями

    public Dispose() {
        super(0.0);
        setName("DISPOSE");
        // власних подій немає,і tnext залишається Double.MAX_VALUE назавжди, тому Model ніколи не обирає цей елемент
    }

    // заявка, що надійшла одразу залишає модель
    @Override
    public void inAct(Job job) {
        outAct(); // quantity++
        arrivalIntervals.record(getTcurr());
        double t = getTcurr() - job.getCreateTime();
        totalTimeInSystem += t;
        timeByType.merge(job.getInitialType(), t, Double::sum);
        countByType.merge(job.getInitialType(), 1, Integer::sum);
    }

    // середній час перебування в системі заявок, що вийшли через цей елемент
    public double getMeanTimeInSystem() {
        return getQuantity() == 0 ? 0.0 : totalTimeInSystem / getQuantity();
    }

    // середній час перебування в системі заявок заданого типу (тип при надходженні)
    public double getMeanTimeInSystem(int type) {
        int n = getQuantity(type);
        return n == 0 ? 0.0 : timeByType.get(type) / n;
    }

    // середній інтервал між надходженнями заявок у цей елемент (тобто між їх виходами з моделі)
    public double getMeanArrivalInterval() {
        return arrivalIntervals.getMean();
    }

    // кількість заявок заданого типу (тип при надходженні), що вийшли
    public int getQuantity(int type) {
        return countByType.getOrDefault(type, 0);
    }

    @Override
    public void printInfo() {
        System.out.println(getName() + " quantity = " + getQuantity());
    }

    @Override
    public void printResult(double simTime) {
        System.out.println(getName() + " quantity (left the network) = " + getQuantity()
                + "\n  mean time in system = " + getMeanTimeInSystem()
                + "\n  mean interval between arrivals = " + arrivalIntervals);
        if (countByType.size() > 1) { // за типами - лише якщо типів кілька
            for (int type : countByType.keySet()) {
                System.out.println("  type " + type + ": quantity = " + getQuantity(type)
                        + ", mean time in system = " + getMeanTimeInSystem(type));
            }
        }
    }
}
