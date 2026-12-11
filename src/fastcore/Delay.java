package fastcore;

import java.util.ArrayList;
import java.util.List;

// елемент чистої затримки (наприклад, перехід між відділеннями): кожна заявка перебуває в ньому
// свій час затримки і ні на кого не чекає; каналів і черги немає, кількість заявок одночасно не обмежена
public class Delay extends Element {
    private final List<Entry> entries = new ArrayList<>(); // заявки, що зараз у затримці (у порядку надходження)
    private int arrivals; // кількість заявок, що надійшли
    private double meanJobs; // накопичена сума (кількість заявок у затримці) * delta
    private double totalDelay; // сума затримок заявок, що вийшли
    private double lastStatTime; // момент, до якого статистику вже пораховано

    // заявка в затримці: момент надходження і момент виходу
    private static class Entry {
        final Job job;
        final double start, end;

        Entry(Job job, double start, double end) {
            this.job = job;
            this.start = start;
            this.end = end;
        }
    }

    public Delay(double delay) {
        super(delay);
        setEventPriority(1); // як і в Process: вихід із затримки виконується раніше за нове надходження
    }

    // заявка надходить і одразу починає свою затримку
    @Override
    public void inAct(Job job) {
        updateStatistics(getTcurr());
        arrivals++;
        entries.add(new Entry(job, getTcurr(), getTcurr() + getDelay()));
        updateState();
    }

    // вихід однієї заявки, затримка якої закінчується в поточний момент
    @Override
    public void outAct() {
        updateStatistics(getTcurr());
        super.outAct(); // quantity++
        Entry done = entries.remove(findFinished());
        totalDelay += done.end - done.start;
        updateState();
        sendToNext(done.job); // заявка йде далі за маршрутом
    }

    // перша за порядком надходження заявка, затримка якої закінчується в поточний момент
    private int findFinished() {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).end == getTcurr()) {
                return i;
            }
        }
        throw new IllegalStateException(getName() + ": немає заявки, що виходить у t = " + getTcurr());
    }

    // state - кількість заявок у затримці, tnext - найближчий момент виходу
    private void updateState() {
        double tmin = Double.MAX_VALUE;
        for (Entry e : entries) {
            if (e.end < tmin) {
                tmin = e.end;
            }
        }
        setState(entries.size());
        setTnext(tmin);
    }

    // лінива статистика: кількість заявок у затримці між змінами стану стала
    @Override
    public void updateStatistics(double t) {
        double delta = t - lastStatTime;
        if (delta <= 0) {
            return;
        }
        lastStatTime = t;
        meanJobs += entries.size() * delta;
    }

    // середня кількість заявок, що одночасно перебувають у затримці
    public double getMeanJobs(double simTime) {
        return meanJobs / simTime;
    }

    // середня затримка заявок, що вийшли
    public double getMeanDelay() {
        return getQuantity() == 0 ? 0.0 : totalDelay / getQuantity();
    }

    public int getArrivals() {
        return arrivals;
    }

    // кількість заявок у затримці зараз
    public int getJobsCount() {
        return entries.size();
    }

    @Override
    public void printInfo() {
        StringBuilder jobs = new StringBuilder();
        for (Entry e : entries) {
            if (jobs.length() > 0) {
                jobs.append(", ");
            }
            jobs.append(e.job).append(" until ").append(e.end);
        }
        System.out.println(getName() + " state = " + getState()
                + " jobs = [" + jobs + "]"
                + " quantity = " + getQuantity()
                + " tnext = " + formatTime(getTnext()));
    }

    @Override
    public void printResult(double simTime) {
        System.out.println(getName()
                + "\n  arrivals = " + arrivals
                + "\n  quantity (left) = " + getQuantity()
                + "\n  mean jobs in delay = " + getMeanJobs(simTime)
                + "\n  mean delay = " + getMeanDelay()
                + routesToString());
    }
}
