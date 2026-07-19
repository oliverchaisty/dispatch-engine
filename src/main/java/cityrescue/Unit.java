package cityrescue;

import cityrescue.enums.*;

public abstract class Unit {
    private int id;
    private UnitType type;
    private int homeStationId;
    private int x;
    private int y;
    private UnitStatus status;
    private int assignedIncidentId;

    public Unit(int id, UnitType type, int homeStationId, int x, int y) {
        this.id = id;
        this.type = type;
        this.homeStationId = homeStationId;
        this.x = x;
        this.y = y;
        this.status = UnitStatus.IDLE;
        this.assignedIncidentId = -1;
    }

    public int getId() { return id; }
    public UnitType getType() { return type; }
    public int getHomeStationId() { return homeStationId; }
    public int getX() { return x; }
    public int getY() { return y; }
    public UnitStatus getStatus() { return status; }
    public int getAssignedIncidentId() { return assignedIncidentId; }

    public void setX(int x) { this.x = x; }
    public void setY(int y) { this.y = y; }
    public void setStatus(UnitStatus status) { this.status = status; }
    public void setAssignedIncidentId(int id) { this.assignedIncidentId = id; }
    public void setHomeStationId(int id) { this.homeStationId = id; }

    public abstract boolean canHandle(IncidentType type);
    public abstract int getTicksToResolve();
}
