package giaction.world;

public enum HealthUnits {
    CHARACTER(100),
    MOB(500);

    private final int perHealthPoint;

    HealthUnits(int perHealthPoint) {
        this.perHealthPoint = perHealthPoint;
    }

    public double display(double vanillaHealth) {
        return vanillaHealth * perHealthPoint;
    }

    public double vanilla(double displayedHealth) {
        return displayedHealth / perHealthPoint;
    }
}
