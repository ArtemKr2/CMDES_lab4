package fastcore;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public class Process extends Element {
    private final Deque<Job> queue = new ArrayDeque<>(); // заявки, що очікують, у порядку надходження
    private QueueDiscipline discipline = QueueDiscipline.FIFO; // правило вибору заявки з черги
    private Comparator<Job> priority; // порівняння заявок для PRIORITY
    private final Map<Integer, DelayParams> typeDelays = new HashMap<>(); // затримки для окремих типів заявок
    private int maxqueue, failure;
    private int arrivals; // кількість заявок, що надійшли в елемент
    private double meanQueue; // накопичена сума queue * delta
    private double meanLoad; // накопичена сума (кількість зайнятих каналів) * delta
    private double lastStatTime; // момент, до якого статистику вже пораховано
    private final IntervalStat arrivalIntervals = new IntervalStat(); // інтервали між надходженнями (без початкових заявок)
    private final IntervalStat departureIntervals = new IntervalStat(); // інтервали між завершеннями обслуговування

    private int channels; // кількість каналів
    private Job[] channelJob; // заявка, що обслуговується в кожному каналі (null - канал вільний)
    private double[] channelTnext; // момент завершення обслуговування в кожному каналі
    private double[] channelLoad; // накопичена зайнятість кожного каналу

    public Process(double delay) {
        super(delay);
        maxqueue = Integer.MAX_VALUE;
        meanQueue = 0.0;
        meanLoad = 0.0;
        setChannels(1);
        setEventPriority(1); // при збігу моментів звільнення пристрою виконується раніше за надходження
    }

    // задати кількість каналів
    public void setChannels(int channels) {
        if (channels < 1) {
            throw new IllegalArgumentException(getName() + ": кількість каналів має бути >= 1");
        }
        updateStatistics(getTcurr());
        this.channels = channels;
        channelJob = new Job[channels];
        channelTnext = new double[channels];
        channelLoad = new double[channels];
        Arrays.fill(channelTnext, Double.MAX_VALUE);
        updateState();
    }

    // початковий стан: зайняти вільний канал заявкою, що завершить обслуговування в момент endTime;
    public void occupyChannel(double endTime) {
        int free = findFreeChannel();
        if (free < 0) {
            throw new IllegalStateException(getName() + ": немає вільного каналу для початкової заявки");
        }
        updateStatistics(getTcurr());
        if (endTime < getTcurr()) {
            throw new IllegalArgumentException(getName() + ": момент завершення " + endTime
                    + " раніше за поточний час " + getTcurr());
        }
        arrivals++;
        channelJob[free] = new Job(getTcurr());
        channelTnext[free] = endTime;
        updateState();
    }

    // початковий стан: поставити в чергу count заявок
    public void addToQueue(int count) {
        if (findFreeChannel() >= 0) {
            throw new IllegalStateException(getName() + ": черга можлива лише коли всі канали зайняті (occupyChannel)");
        }
        if (queue.size() + count > maxqueue) {
            throw new IllegalStateException(getName() + ": у черзі немає місця для " + count + " заявок");
        }
        updateStatistics(getTcurr());
        for (int i = 0; i < count; i++) {
            arrivals++;
            queue.addLast(new Job(getTcurr()));
        }
    }

    // перестроювання: забрати з черги заявку, що стоїть останньою
    // заявка переходить до іншого елемента, тому тут вона більше не рахується як надходження
    public Job removeLastFromQueue() {
        if (queue.isEmpty()) {
            throw new IllegalStateException(getName() + ": черга порожня, немає заявки для перестроювання");
        }
        updateStatistics(getTcurr());
        arrivals--;
        return queue.pollLast();
    }

    // перестроювання: прийняти заявку з черги іншого елемента
    // це не нове надходження, тому інтервал між надходженнями не змінюється
    public void acceptMovedJob(Job job) {
        updateStatistics(getTcurr());
        int free = findFreeChannel();
        if (free >= 0) {
            // є вільний канал - заявка одразу починає обслуговування
            double delay = getDelay(job);
            channelJob[free] = job;
            channelTnext[free] = getTcurr() + delay;
            updateState();
        } else if (queue.size() < maxqueue) {
            queue.addLast(job);
        } else {
            throw new IllegalStateException(getName() + ": немає місця для заявки, що перестроюється");
        }
        arrivals++;
    }

    // надходження нової заявки
    @Override
    public void inAct(Job job) {
        updateStatistics(getTcurr()); // спершу площа за проміжок, на якому стан ще був старий
        arrivals++;
        arrivalIntervals.record(getTcurr());
        int free = findFreeChannel();
        if (free >= 0) {                    // є вільне місце
            double delay = getDelay(job);
            channelJob[free] = job;
            channelTnext[free] = getTcurr() + delay;
            updateState();
        } else if (queue.size() < maxqueue) { // усі канали зайняті - в чергу
            queue.addLast(job);
        } else {
            failure++; // черга заповнена - замовлення відхиляється
        }
    }

    // завершення обслуговування в одному каналі
    @Override
    public void outAct() {
        updateStatistics(getTcurr()); // спершу площа за проміжок, на якому стан ще був старий
        super.outAct();
        departureIntervals.record(getTcurr());

        int ch = findFinishedChannel();
        Job done = channelJob[ch]; // заявка, що завершила обслуговування
        if (!queue.isEmpty()) {
            // заявка з черги одразу займає канал, що звільнився
            Job next = takeFromQueue();
            double delay = getDelay(next); // затримка залежить від типу заявки, тому спершу обираємо заявку
            channelJob[ch] = next;
            channelTnext[ch] = getTcurr() + delay;
        } else {
            channelJob[ch] = null;
            channelTnext[ch] = Double.MAX_VALUE;
        }
        updateState();

        sendToNext(done); // заявка йде далі за маршрутом
    }

    // параметри затримки для окремого типу заявок
    private static class DelayParams {
        final String distribution;
        final double mean, dev;

        DelayParams(String distribution, double mean, double dev) {
            this.distribution = distribution;
            this.mean = mean;
            this.dev = dev;
        }
    }

    // затримка обслуговування для заявки: якщо для її типу задано окремі параметри - за ними, інакше як для елемента
    private double getDelay(Job job) {
        DelayParams params = typeDelays.get(job.getType());
        if (params == null) {
            return getDelay();
        }
        return generateDelay(params.distribution, params.mean, params.dev);
    }

    // вибирає заявку з черги за заданим правилом і видаляє її з черги
    private Job takeFromQueue() {
        switch (discipline) {
            case LIFO:
                return queue.pollLast();
            case PRIORITY:
                Job best = null;
                for (Job job : queue) { // від найдавнішої до найновішої
                    if (best == null || priority.compare(job, best) < 0) { // строго менша: серед рівних лишається давніша
                        best = job;
                    }
                }
                queue.removeFirstOccurrence(best);
                return best;
            default:
                return queue.pollFirst();
        }
    }

    // перший вільний канал за номером або -1, якщо всі зайняті
    private int findFreeChannel() {
        for (int i = 0; i < channels; i++) {
            if (channelJob[i] == null) {
                return i;
            }
        }
        return -1;
    }

    // канал, у якому обслуговування завершується в поточний момент
    private int findFinishedChannel() {
        for (int i = 0; i < channels; i++) {
            if (channelJob[i] != null && channelTnext[i] == getTcurr()) {
                return i;
            }
        }
        throw new IllegalStateException(getName() + ": немає каналу, що завершує обслуговування в t = " + getTcurr());
    }

    // state - кількість зайнятих каналів, tnext - найближче завершення серед усіх каналів
    private void updateState() {
        int busy = 0;
        double tmin = Double.MAX_VALUE;
        for (int i = 0; i < channels; i++) {
            if (channelJob[i] != null) {
                busy++;
            }
            if (channelTnext[i] < tmin) {
                tmin = channelTnext[i];
            }
        }
        setState(busy);
        setTnext(tmin);
    }

    // збір статистики, лише коли зміна стану. площа під графіками черги і зайнятості від lastStatTime до t одним прямокутником,
    // бо між змінами стану черга і зайняті канали не змінюються
    @Override
    public void updateStatistics(double t) {
        double delta = t - lastStatTime;
        if (delta <= 0) {
            return;
        }
        lastStatTime = t;
        meanQueue += queue.size() * delta;
        meanLoad += getState() * delta;
        for (int i = 0; i < channels; i++) {
            if (channelJob[i] != null) {
                channelLoad[i] += delta;
            }
        }
    }

    public double getFailureProbability() {
        return arrivals == 0 ? 0.0 : (double) failure / arrivals;
    }

    public double getMeanQueueLength(double simTime) {
        return meanQueue / simTime;
    }

    // середня кількість зайнятих каналів
    public double getMeanBusyChannels(double simTime) {
        return meanLoad / simTime;
    }

    // середнє завантаження одного каналу (від 0 до 1)
    public double getMeanLoad(double simTime) {
        return meanLoad / simTime / channels;
    }

    // середнє завантаження каналу з номером i
    public double getChannelLoad(int i, double simTime) {
        return channelLoad[i] / simTime;
    }

    @Override
    public void printInfo() {
        StringBuilder jobs = new StringBuilder();
        StringBuilder tnexts = new StringBuilder();
        for (int i = 0; i < channels; i++) {
            if (i > 0) {
                jobs.append(", ");
                tnexts.append(", ");
            }
            jobs.append(channelJob[i] == null ? "-" : channelJob[i].toString());
            tnexts.append(formatTime(channelTnext[i]));
        }
        System.out.println(getName() + " state = " + getState()
                + " channels = [" + jobs + "]"
                + " queue = " + queue.size() + " " + queue
                + " quantity = " + getQuantity()
                + " failure = " + failure
                + " tnext = [" + tnexts + "]");
    }

    @Override
    public void printResult(double simTime) {
        StringBuilder loads = new StringBuilder();
        for (int i = 0; i < channels; i++) {
            loads.append("\n    channel ").append(i + 1).append(" load = ").append(getChannelLoad(i, simTime));
        }
        System.out.println(getName()
                + "\n  channels = " + channels
                + "\n  arrivals = " + arrivals
                + "\n  quantity (served) = " + getQuantity()
                + "\n  failure = " + failure
                + "\n  failure probability = " + getFailureProbability()
                + "\n  mean queue length = " + getMeanQueueLength(simTime)
                + "\n  mean busy channels = " + getMeanBusyChannels(simTime)
                + "\n  mean load (per channel) = " + getMeanLoad(simTime)
                + loads
                + "\n  mean interval between arrivals = " + arrivalIntervals
                + "\n  mean interval between departures = " + departureIntervals
                + routesToString());
    }

    public int getChannels() {
        return channels;
    }

    // кількість заявок у черзі
    public int getQueue() {
        return queue.size();
    }

    // кількість заявок у СМО
    public int getJobsCount() {
        return queue.size() + getState();
    }

    // FIFO або LIFO
    public void setQueueDiscipline(QueueDiscipline discipline) {
        if (discipline == QueueDiscipline.PRIORITY) {
            throw new IllegalArgumentException(getName() + ": для PRIORITY використовуйте setQueuePriority(...)");
        }
        this.discipline = discipline;
    }

    // вибір з черги за пріоритетом: comparator.compare(a, b) < 0 означає, що a обслуговується раніше за b
    public void setQueuePriority(Comparator<Job> priority) {
        this.discipline = QueueDiscipline.PRIORITY;
        this.priority = priority;
    }

    // окремий закон розподілу часу обслуговування для заявок заданого типу
    public void setDelayForType(int type, String distribution, double mean) {
        setDelayForType(type, distribution, mean, 0.0);
    }

    public void setDelayForType(int type, String distribution, double mean, double dev) {
        typeDelays.put(type, new DelayParams(distribution, mean, dev));
    }

    public QueueDiscipline getQueueDiscipline() {
        return discipline;
    }

    public int getMaxqueue() {
        return maxqueue;
    }

    public void setMaxqueue(int maxqueue) {
        this.maxqueue = maxqueue;
    }

    public int getFailure() {
        return failure;
    }

    public int getArrivals() {
        return arrivals;
    }

    // середній інтервал між надходженнями
    public double getMeanArrivalInterval() {
        return arrivalIntervals.getMean();
    }

    // середній інтервал між завершеннями обслуговування (у будь-якому каналі)
    public double getMeanDepartureInterval() {
        return departureIntervals.getMean();
    }
}
