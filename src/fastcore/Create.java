package fastcore;

import common.FunRand;

public class Create extends Element {
    private int[] jobTypes; // null - усі заявки типу 1
    private double[] typeProbabilities;
    private Job lastJob; // остання створена заявка (для протоколу)

    public Create(double delay) {
        super(delay);
        setTnext(0.0); // імітація розпочинається з події Create
    }

    @Override
    public void outAct() {
        super.outAct();
        setTnext(getTcurr() + getDelay()); // момент наступного надходження

        lastJob = createJob();
        sendToNext(lastJob);
    }

    @Override
    public void printInfo() {
        System.out.println(getName() + " state = " + getState()
                + " quantity = " + getQuantity()
                + " last job = " + (lastJob == null ? "-" : lastJob.toString())
                + " tnext = " + formatTime(getTnext()));
    }

    // створення нової заявки з моментом створення tcurr (нащадки можуть задавати тип заявки)
    protected Job createJob() {
        return new Job(getTcurr(), chooseType());
    }

    // типи заявок і ймовірності їх появи, наприклад {1, 2, 3} і {0.5, 0.1, 0.4}
    public void setJobTypes(int[] types, double[] probabilities) {
        if (types.length == 0 || types.length != probabilities.length) {
            throw new IllegalArgumentException(getName() + ": масиви типів і ймовірностей мають бути однакової довжини > 0");
        }
        double sum = 0;
        for (double p : probabilities) {
            if (!(p > 0 && p <= 1)) {
                throw new IllegalArgumentException(getName() + ": ймовірність типу має бути в (0, 1], отримано " + p);
            }
            sum += p;
        }
        if (Math.abs(sum - 1.0) > 1e-9) {
            throw new IllegalArgumentException(getName() + ": сума ймовірностей типів = " + sum + ", а має бути 1");
        }
        jobTypes = types.clone();
        typeProbabilities = probabilities.clone();
    }

    // тип нової заявки (дефолтний тип заявки це 1)
    private int chooseType() {
        if (jobTypes == null) {
            return 1;
        }
        double r = FunRand.unif(0.0, 1.0);
        double cumulative = 0;
        for (int i = 0; i < jobTypes.length; i++) {
            cumulative += typeProbabilities[i];
            if (r < cumulative) {
                return jobTypes[i];
            }
        }
        return jobTypes[jobTypes.length - 1];
    }
}
