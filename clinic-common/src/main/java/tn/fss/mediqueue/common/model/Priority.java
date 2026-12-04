package tn.fss.mediqueue.common.model;

/** Plus le niveau est petit, plus le passage est prioritaire. */
public enum Priority {
    LEVEL_1(1),
    LEVEL_2(2),
    LEVEL_3(3),
    LEVEL_4(4),
    LEVEL_5(5);

    private final int level;

    Priority(int level) {
        this.level = level;
    }

    public int getLevel() {
        return level;
    }
}
