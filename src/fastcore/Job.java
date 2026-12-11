package fastcore;

// заявка (замовлення)
public class Job {
    private static int nextId = 0;
    private static boolean printType = false; // друкувати тип заявки у протоколі (#4(1) замість #4)

    private final int id;
    private final int initialType; // тип при надходженні (не змінюється, за ним Dispose рахує статистику)
    private int type; // поточний тип заявки (може змінитися)
    private final double createTime; // момент створення заявки (для часу перебування в системі)

    public Job(double createTime) {
        this(createTime, 1);
    }

    public Job(double createTime, int type) {
        this.id = nextId++;
        this.createTime = createTime;
        this.initialType = type;
        this.type = type;
    }

    // нумерація заявок починається з 0 (викликається при створенні нової моделі)
    static void resetIds() {
        nextId = 0;
    }

    // вмикається через Model.setPrintJobTypes
    static void setPrintType(boolean printType) {
        Job.printType = printType;
    }

    public int getId() {
        return id;
    }

    // поточний тип: за ним працюють пріоритет черги, час обслуговування і маршрути
    public int getType() {
        return type;
    }

    // тип при надходженні в модель
    public int getInitialType() {
        return initialType;
    }

    public void setType(int type) {
        this.type = type;
    }

    public double getCreateTime() {
        return createTime;
    }

    @Override
    public String toString() {
        if (!printType) {
            return "#" + id;
        }
        // #7(1) - тип не змінювався, #7(2->1) - надійшла як тип 2, зараз тип 1
        return type == initialType ? "#" + id + "(" + type + ")" : "#" + id + "(" + initialType + "->" + type + ")";
    }
}
