package fastcore;

// середній інтервал між послідовними подіями (надходженнями або виходами)
public class IntervalStat {
    private double first, last; // моменти першої та останньої події
    private int count; // кількість подій

    public void record(double t) {
        if (count == 0) {
            first = t;
        }
        last = t;
        count++;
    }

    // (tn - t1) / (n - 1): сума інтервалів між сусідніми подіями дорівнює tn - t1;
    // якщо подій менше двох - інтервалу немає
    public double getMean() {
        return count < 2 ? 0.0 : (last - first) / (count - 1);
    }

    public int getCount() {
        return count;
    }

    @Override
    public String toString() {
        return count < 2 ? "-" : String.valueOf(getMean());
    }
}
