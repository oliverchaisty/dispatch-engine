package cityrescue;

import cityrescue.enums.*;
import cityrescue.exceptions.*;

/**
 * Main implementation of the CityRescue emergency dispatch simulator.
 *
 * <p>This class manages a 2D grid city map, a set of stations, emergency
 * units based at those stations, and incidents that unfold over time.
 * Simulation time is advanced by calling {@link #tick()}, and units are
 * assigned to incidents by calling {@link #dispatch()}.
 *
 */
public class CityRescueImpl implements CityRescue {

    // ---------------------------------------------------------------
    // Constants
    // ---------------------------------------------------------------

    /** Maximum number of stations that can exist simultaneously. */
    private static final int MAX_STATIONS = 20;

    /** Maximum number of units that can exist simultaneously. */
    private static final int MAX_UNITS = 50;

    /** Maximum number of incidents that can be recorded. */
    private static final int MAX_INCIDENTS = 200;

    // ---------------------------------------------------------------
    // Fields
    // ---------------------------------------------------------------

    /** The city grid — handles bounds checking and obstacle tracking. */
    private CityMap map;

    private Station[] stations;
    private int stationCount;
    private int nextStationId = 1;

    private Unit[] units;
    private int unitCount;
    private int nextUnitId = 1;

    private Incident[] incidents;
    private int incidentCount;
    private int nextIncidentId = 1;

    /** The current simulation tick. Starts at 0 and increments once per {@link #tick()} call. */
    private int currentTick;

    // ---------------------------------------------------------------
    // Private helpers — finding entities by ID
    // ---------------------------------------------------------------

    /**
     * Returns the Station with the given ID, or null if not found.
     *
     * @param id the station ID to search for
     * @return the matching Station, or null
     */
    private Station findStation(int id) {
        for (int i = 0; i < stationCount; i++) {
            if (stations[i].getId() == id) return stations[i];
        }
        return null;
    }

    /**
     * Returns the Unit with the given ID, or null if not found.
     *
     * @param id the unit ID to search for
     * @return the matching Unit, or null
     */
    private Unit findUnit(int id) {
        for (int i = 0; i < unitCount; i++) {
            if (units[i].getId() == id) return units[i];
        }
        return null;
    }

    /**
     * Returns the Incident with the given ID, or null if not found.
     * Note: cancelled and resolved incidents remain in the array and can still be found.
     *
     * @param id the incident ID to search for
     * @return the matching Incident, or null
     */
    private Incident findIncident(int id) {
        for (int i = 0; i < incidentCount; i++) {
            if (incidents[i].getId() == id) return incidents[i];
        }
        return null;
    }

    // ---------------------------------------------------------------
    // Private helpers — formatting output
    // ---------------------------------------------------------------

    /**
     * Formats a Unit as a string matching the specification output format.
     * Includes a WORK= field only when the unit is AT_SCENE.
     *
     * <p>Format: {@code U#<id> TYPE=<type> HOME=<stationId> LOC=(<x>,<y>) STATUS=<status> INCIDENT=<id|->[  WORK=<n>]}
     *
     * @param u the unit to format
     * @return the formatted string
     */
    private String formatUnit(Unit u) {
        String incidentField = u.getAssignedIncidentId() == -1
                ? "-"
                : String.valueOf(u.getAssignedIncidentId());

        String result = "U#" + u.getId()
                + " TYPE=" + u.getType()
                + " HOME=" + u.getHomeStationId()
                + " LOC=(" + u.getX() + "," + u.getY() + ")"
                + " STATUS=" + u.getStatus()
                + " INCIDENT=" + incidentField;

        // WORK= is only shown when the unit is actively working on-scene
        if (u.getStatus() == UnitStatus.AT_SCENE) {
            Incident inc = findIncident(u.getAssignedIncidentId());
            if (inc != null) {
                result += " WORK=" + inc.getTicksRemaining();
            }
        }
        return result;
    }

    /**
     * Formats an Incident as a string matching the specification output format.
     *
     * <p>Format: {@code I#<id> TYPE=<type> SEV=<severity> LOC=(<x>,<y>) STATUS=<status> UNIT=<id|->}
     *
     * @param inc the incident to format
     * @return the formatted string
     */
    private String formatIncident(Incident inc) {
        String unitField = inc.getAssignedUnitId() == -1
                ? "-"
                : String.valueOf(inc.getAssignedUnitId());

        return "I#" + inc.getId()
                + " TYPE=" + inc.getType()
                + " SEV=" + inc.getSeverity()
                + " LOC=(" + inc.getX() + "," + inc.getY() + ")"
                + " STATUS=" + inc.getStatus()
                + " UNIT=" + unitField;
    }

    // ---------------------------------------------------------------
    // Private helper — unit movement
    // ---------------------------------------------------------------

    /**
     * Moves a unit one cell toward its target using the deterministic movement rule.
     *
     * <p>Directions are evaluated in fixed order: N, E, S, W.
     * <ol>
     *   <li>Take the first legal move (in bounds and not blocked) that reduces
     *       Manhattan distance to the target.</li>
     *   <li>If no move reduces distance, take the first legal move in direction order.</li>
     *   <li>If no legal move exists at all, the unit stays put this tick.</li>
     * </ol>
     *
     * <p>Note: this rule does not perform pathfinding and may cause a unit to
     * oscillate if obstacles block a direct route.
     *
     * @param u       the unit to move
     * @param targetX the x coordinate of the destination
     * @param targetY the y coordinate of the destination
     */
    private void moveUnit(Unit u, int targetX, int targetY) {
        // Directions in fixed order: N, E, S, W
        // N = y-1, E = x+1, S = y+1, W = x-1
        int[] dx = {0, 1, 0, -1};
        int[] dy = {-1, 0, 1, 0};

        int currentDist = Math.abs(u.getX() - targetX) + Math.abs(u.getY() - targetY);

        // Pass 1: find the first move that reduces Manhattan distance
        for (int d = 0; d < 4; d++) {
            int nx = u.getX() + dx[d];
            int ny = u.getY() + dy[d];
            if (!map.isPassable(nx, ny)) continue;
            int newDist = Math.abs(nx - targetX) + Math.abs(ny - targetY);
            if (newDist < currentDist) {
                u.setX(nx);
                u.setY(ny);
                return;
            }
        }

        // Pass 2: no improving move — take the first legal move in direction order
        for (int d = 0; d < 4; d++) {
            int nx = u.getX() + dx[d];
            int ny = u.getY() + dy[d];
            if (!map.isPassable(nx, ny)) continue;
            u.setX(nx);
            u.setY(ny);
            return;
        }

        // Pass 3: no legal move at all — unit stays put this tick
    }

    // ---------------------------------------------------------------
    // Interface implementation — grid
    // ---------------------------------------------------------------

    /**
     * Initialises a fresh simulation with the given grid dimensions.
     * All stations, units, incidents, obstacles, and the tick counter are reset.
     *
     * @param width  the number of grid columns (must be &gt; 0)
     * @param height the number of grid rows (must be &gt; 0)
     * @throws InvalidGridException if width or height is not positive
     */
    @Override
    public void initialise(int width, int height) throws InvalidGridException {
        if (width <= 0 || height <= 0) {
            throw new InvalidGridException("Width and height must be positive");
        }

        map = new CityMap(width, height);

        stations = new Station[MAX_STATIONS];
        stationCount = 0;
        nextStationId = 1;

        units = new Unit[MAX_UNITS];
        unitCount = 0;
        nextUnitId = 1;

        incidents = new Incident[MAX_INCIDENTS];
        incidentCount = 0;
        nextIncidentId = 1;

        currentTick = 0;
    }

    /**
     * Returns the current grid dimensions as {width, height}.
     *
     * @return an int array of length 2: [width, height]
     */
    @Override
    public int[] getGridSize() {
        return new int[]{map.getWidth(), map.getHeight()};
    }

    /**
     * Places an obstacle at the given grid cell, blocking movement through it.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @throws InvalidLocationException if the coordinates are out of bounds
     */
    @Override
    public void addObstacle(int x, int y) throws InvalidLocationException {
        map.addObstacle(x, y);
    }

    /**
     * Removes the obstacle at the given grid cell.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @throws InvalidLocationException if the coordinates are out of bounds
     */
    @Override
    public void removeObstacle(int x, int y) throws InvalidLocationException {
        map.removeObstacle(x, y);
    }

    // ---------------------------------------------------------------
    // Interface implementation — stations
    // ---------------------------------------------------------------

    /**
     * Adds a new station at the given location and returns its assigned ID.
     * Station IDs start at 1 and are never reused.
     *
     * @param name the station name (must not be blank)
     * @param x    the x coordinate (must be in bounds and not blocked)
     * @param y    the y coordinate (must be in bounds and not blocked)
     * @return the new station's ID
     * @throws InvalidNameException     if the name is null or blank
     * @throws InvalidLocationException if the location is out of bounds or blocked
     * @throws CapacityExceededException if MAX_STATIONS has been reached
     */
    @Override
    public int addStation(String name, int x, int y)
            throws InvalidNameException, InvalidLocationException {
        if (name == null || name.trim().isEmpty()) {
            throw new InvalidNameException("Station name cannot be blank");
        }
        if (!map.inBounds(x, y)) {
            throw new InvalidLocationException("Location out of bounds: (" + x + "," + y + ")");
        }
        if (map.isBlocked(x, y)) {
            throw new InvalidLocationException("Cannot place station on a blocked cell");
        }
        if (stationCount >= MAX_STATIONS) {
            throw new CapacityExceededException("Maximum number of stations (" + MAX_STATIONS + ") reached");
        }

        Station s = new Station(nextStationId, name, x, y, MAX_UNITS);
        stations[stationCount] = s;
        stationCount++;
        nextStationId++;
        return s.getId();
    }

    /**
     * Removes the station with the given ID.
     * A station can only be removed if it currently owns no units.
     *
     * @param stationId the ID of the station to remove
     * @throws IDNotRecognisedException if no station with that ID exists
     * @throws IllegalStateException    if the station still has units based there
     */
    @Override
    public void removeStation(int stationId)
            throws IDNotRecognisedException, IllegalStateException {
        Station s = findStation(stationId);
        if (s == null) throw new IDNotRecognisedException("No station with ID: " + stationId);
        if (s.getUnitCount() > 0) throw new IllegalStateException("Station still has units — decommission them first");

        // Shift the array left to fill the gap
        for (int i = 0; i < stationCount; i++) {
            if (stations[i].getId() == stationId) {
                for (int j = i; j < stationCount - 1; j++) {
                    stations[j] = stations[j + 1];
                }
                stations[stationCount - 1] = null;
                stationCount--;
                return;
            }
        }
    }

    /**
     * Updates the maximum unit capacity of the given station.
     * The new capacity must be positive and must not be less than the
     * station's current unit count.
     *
     * @param stationId the ID of the station to update
     * @param maxUnits  the new capacity (must be &gt; 0 and &ge; current unit count)
     * @throws IDNotRecognisedException if no station with that ID exists
     * @throws InvalidCapacityException if maxUnits is invalid
     */
    @Override
    public void setStationCapacity(int stationId, int maxUnits)
            throws IDNotRecognisedException, InvalidCapacityException {
        Station s = findStation(stationId);
        if (s == null) throw new IDNotRecognisedException("No station with ID: " + stationId);
        if (maxUnits <= 0) throw new InvalidCapacityException("Capacity must be greater than zero");
        if (maxUnits < s.getUnitCount()) {
            throw new InvalidCapacityException("New capacity (" + maxUnits
                    + ") is less than current unit count (" + s.getUnitCount() + ")");
        }
        s.setCapacity(maxUnits);
    }

    /**
     * Returns the IDs of all existing stations in ascending order.
     *
     * @return sorted array of station IDs
     */
    @Override
    public int[] getStationIds() {
        int[] ids = new int[stationCount];
        for (int i = 0; i < stationCount; i++) {
            ids[i] = stations[i].getId();
        }
        sortAscending(ids);
        return ids;
    }

    // ---------------------------------------------------------------
    // Interface implementation — units
    // ---------------------------------------------------------------

    /**
     * Adds a new unit of the given type to the given station and returns its ID.
     * The unit starts IDLE at the station's location.
     * Unit IDs start at 1 and are never reused.
     *
     * @param stationId the ID of the home station
     * @param type      the type of unit to create (must not be null)
     * @return the new unit's ID
     * @throws IDNotRecognisedException  if no station with that ID exists
     * @throws InvalidUnitException      if type is null
     * @throws IllegalStateException     if the station has no free capacity
     * @throws CapacityExceededException if MAX_UNITS has been reached
     */
    @Override
    public int addUnit(int stationId, UnitType type)
            throws IDNotRecognisedException, InvalidUnitException, IllegalStateException {
        Station s = findStation(stationId);
        if (s == null) throw new IDNotRecognisedException("No station with ID: " + stationId);
        if (type == null) throw new InvalidUnitException("Unit type cannot be null");
        if (!s.hasSpace()) throw new IllegalStateException("Station is at full capacity");
        if (unitCount >= MAX_UNITS) throw new CapacityExceededException("Maximum number of units (" + MAX_UNITS + ") reached");

        Unit u;
        if (type == UnitType.AMBULANCE) {
            u = new Ambulance(nextUnitId, stationId, s.getX(), s.getY());
        } else if (type == UnitType.FIRE_ENGINE) {
            u = new FireEngine(nextUnitId, stationId, s.getX(), s.getY());
        } else {
            u = new PoliceCar(nextUnitId, stationId, s.getX(), s.getY());
        }

        units[unitCount] = u;
        unitCount++;
        nextUnitId++;
        s.addUnit(u.getId());
        return u.getId();
    }

    /**
     * Permanently removes a unit from the simulation.
     * A unit can only be decommissioned when it is IDLE or OUT_OF_SERVICE
     * (not EN_ROUTE or AT_SCENE).
     *
     * @param unitId the ID of the unit to remove
     * @throws IDNotRecognisedException if no unit with that ID exists
     * @throws IllegalStateException    if the unit is currently active (EN_ROUTE or AT_SCENE)
     */
    @Override
    public void decommissionUnit(int unitId)
            throws IDNotRecognisedException, IllegalStateException {
        Unit u = findUnit(unitId);
        if (u == null) throw new IDNotRecognisedException("No unit with ID: " + unitId);
        if (u.getStatus() == UnitStatus.EN_ROUTE || u.getStatus() == UnitStatus.AT_SCENE) {
            throw new IllegalStateException("Cannot decommission a unit that is currently active");
        }

        // Remove from home station's unit list
        Station s = findStation(u.getHomeStationId());
        if (s != null) s.removeUnit(unitId);

        // Remove from units array by shifting left
        for (int i = 0; i < unitCount; i++) {
            if (units[i].getId() == unitId) {
                for (int j = i; j < unitCount - 1; j++) {
                    units[j] = units[j + 1];
                }
                units[unitCount - 1] = null;
                unitCount--;
                return;
            }
        }
    }

    /**
     * Transfers a unit to a new home station.
     * The unit must be IDLE, and the destination must have free capacity.
     * After transfer the unit's location becomes the destination station's location.
     *
     * @param unitId       the ID of the unit to transfer
     * @param newStationId the ID of the destination station
     * @throws IDNotRecognisedException if either ID is not recognised
     * @throws IllegalStateException    if the unit is not IDLE or the destination is full
     */
    @Override
    public void transferUnit(int unitId, int newStationId)
            throws IDNotRecognisedException, IllegalStateException {
        Unit u = findUnit(unitId);
        if (u == null) throw new IDNotRecognisedException("No unit with ID: " + unitId);
        Station dest = findStation(newStationId);
        if (dest == null) throw new IDNotRecognisedException("No station with ID: " + newStationId);
        if (u.getStatus() != UnitStatus.IDLE) {
            throw new IllegalStateException("Unit must be IDLE to be transferred");
        }
        if (!dest.hasSpace()) {
            throw new IllegalStateException("Destination station is at full capacity");
        }

        Station old = findStation(u.getHomeStationId());
        if (old != null) old.removeUnit(unitId);

        dest.addUnit(unitId);
        u.setHomeStationId(newStationId);
        u.setX(dest.getX());
        u.setY(dest.getY());
    }

    /**
     * Sets or clears the OUT_OF_SERVICE flag on a unit.
     * A unit can only be put out of service when it is IDLE.
     * Clearing the flag returns the unit to IDLE.
     *
     * @param unitId     the ID of the unit
     * @param outOfService true to mark out of service, false to return to IDLE
     * @throws IDNotRecognisedException if no unit with that ID exists
     * @throws IllegalStateException    if setting true but the unit is not IDLE
     */
    @Override
    public void setUnitOutOfService(int unitId, boolean outOfService)
            throws IDNotRecognisedException, IllegalStateException {
        Unit u = findUnit(unitId);
        if (u == null) throw new IDNotRecognisedException("No unit with ID: " + unitId);
        if (outOfService && u.getStatus() != UnitStatus.IDLE) {
            throw new IllegalStateException("Unit must be IDLE before being set out of service");
        }
        u.setStatus(outOfService ? UnitStatus.OUT_OF_SERVICE : UnitStatus.IDLE);
    }

    /**
     * Returns the IDs of all existing units in ascending order.
     *
     * @return sorted array of unit IDs
     */
    @Override
    public int[] getUnitIds() {
        int[] ids = new int[unitCount];
        for (int i = 0; i < unitCount; i++) {
            ids[i] = units[i].getId();
        }
        sortAscending(ids);
        return ids;
    }

    /**
     * Returns a formatted description of a single unit.
     *
     * @param unitId the ID of the unit
     * @return formatted unit string
     * @throws IDNotRecognisedException if no unit with that ID exists
     */
    @Override
    public String viewUnit(int unitId) throws IDNotRecognisedException {
        Unit u = findUnit(unitId);
        if (u == null) throw new IDNotRecognisedException("No unit with ID: " + unitId);
        return formatUnit(u);
    }

    // ---------------------------------------------------------------
    // Interface implementation — incidents
    // ---------------------------------------------------------------

    /**
     * Records a new incident at the given location and returns its ID.
     * The incident starts with status REPORTED and no unit assigned.
     * Incident IDs start at 1 and are never reused.
     *
     * @param type     the type of incident (must not be null)
     * @param severity the severity level (must be 1–5)
     * @param x        the x coordinate (must be in bounds and not blocked)
     * @param y        the y coordinate (must be in bounds and not blocked)
     * @return the new incident's ID
     * @throws InvalidSeverityException  if severity is outside the range 1–5
     * @throws InvalidLocationException  if the location is out of bounds or blocked
     * @throws CapacityExceededException if MAX_INCIDENTS has been reached
     */
    @Override
    public int reportIncident(IncidentType type, int severity, int x, int y)
            throws InvalidSeverityException, InvalidLocationException {
        if (severity < 1 || severity > 5) {
            throw new InvalidSeverityException("Severity must be between 1 and 5");
        }
        if (!map.inBounds(x, y)) {
            throw new InvalidLocationException("Location out of bounds: (" + x + "," + y + ")");
        }
        if (map.isBlocked(x, y)) {
            throw new InvalidLocationException("Cannot report incident on a blocked cell");
        }
        if (incidentCount >= MAX_INCIDENTS) {
            throw new CapacityExceededException("Maximum number of incidents (" + MAX_INCIDENTS + ") reached");
        }

        Incident inc = new Incident(nextIncidentId, type, severity, x, y);
        incidents[incidentCount] = inc;
        incidentCount++;
        nextIncidentId++;
        return inc.getId();
    }

    /**
     * Cancels an incident. Only REPORTED or DISPATCHED incidents can be cancelled.
     * If the incident was DISPATCHED, the assigned unit is immediately released to IDLE
     * at its current location.
     *
     * @param incidentId the ID of the incident to cancel
     * @throws IDNotRecognisedException if no incident with that ID exists
     * @throws IllegalStateException    if the incident is IN_PROGRESS, RESOLVED, or already CANCELLED
     */
    @Override
    public void cancelIncident(int incidentId)
            throws IDNotRecognisedException, IllegalStateException {
        Incident inc = findIncident(incidentId);
        if (inc == null) throw new IDNotRecognisedException("No incident with ID: " + incidentId);
        if (inc.getStatus() != IncidentStatus.REPORTED
                && inc.getStatus() != IncidentStatus.DISPATCHED) {
            throw new IllegalStateException("Only REPORTED or DISPATCHED incidents can be cancelled");
        }

        // Release the assigned unit if one was on its way
        if (inc.getStatus() == IncidentStatus.DISPATCHED) {
            Unit u = findUnit(inc.getAssignedUnitId());
            if (u != null) {
                u.setStatus(UnitStatus.IDLE);
                u.setAssignedIncidentId(-1);
            }
        }

        // Cancelled incidents remain in the array so they can still be looked up
        inc.setStatus(IncidentStatus.CANCELLED);
        inc.setAssignedUnitId(-1);
    }

    /**
     * Changes the severity of an incident.
     * Cannot be applied to RESOLVED or CANCELLED incidents.
     *
     * @param incidentId  the ID of the incident
     * @param newSeverity the new severity level (must be 1–5)
     * @throws IDNotRecognisedException if no incident with that ID exists
     * @throws InvalidSeverityException if newSeverity is outside the range 1–5
     * @throws IllegalStateException    if the incident is RESOLVED or CANCELLED
     */
    @Override
    public void escalateIncident(int incidentId, int newSeverity)
            throws IDNotRecognisedException, InvalidSeverityException, IllegalStateException {
        Incident inc = findIncident(incidentId);
        if (inc == null) throw new IDNotRecognisedException("No incident with ID: " + incidentId);
        if (newSeverity < 1 || newSeverity > 5) {
            throw new InvalidSeverityException("Severity must be between 1 and 5");
        }
        if (inc.getStatus() == IncidentStatus.RESOLVED
                || inc.getStatus() == IncidentStatus.CANCELLED) {
            throw new IllegalStateException("Cannot change severity of a finished incident");
        }
        inc.setSeverity(newSeverity);
    }

    /**
     * Returns the IDs of all recorded incidents (including resolved and cancelled)
     * in ascending order.
     *
     * @return sorted array of incident IDs
     */
    @Override
    public int[] getIncidentIds() {
        int[] ids = new int[incidentCount];
        for (int i = 0; i < incidentCount; i++) {
            ids[i] = incidents[i].getId();
        }
        sortAscending(ids);
        return ids;
    }

    /**
     * Returns a formatted description of a single incident.
     *
     * @param incidentId the ID of the incident
     * @return formatted incident string
     * @throws IDNotRecognisedException if no incident with that ID exists
     */
    @Override
    public String viewIncident(int incidentId) throws IDNotRecognisedException {
        Incident inc = findIncident(incidentId);
        if (inc == null) throw new IDNotRecognisedException("No incident with ID: " + incidentId);
        return formatIncident(inc);
    }

    // ---------------------------------------------------------------
    // Interface implementation — simulation
    // ---------------------------------------------------------------

    /**
     * Assigns available units to REPORTED incidents.
     *
     * <p>Incidents are processed in ascending incidentId order. For each
     * REPORTED incident, the best eligible unit is selected using these
     * tie-breakers in order:
     * <ol>
     *   <li>Shortest Manhattan distance to the incident.</li>
     *   <li>Lowest unitId.</li>
     *   <li>Lowest homeStationId.</li>
     * </ol>
     *
     * <p>An eligible unit must: be of the correct type for the incident,
     * be IDLE, and not be OUT_OF_SERVICE.
     *
     * <p>On assignment: the incident becomes DISPATCHED and the unit becomes EN_ROUTE.
     * This method never throws.
     */
    @Override
    public void dispatch() {
        int[] ids = getIncidentIds();
        for (int i = 0; i < ids.length; i++) {
            Incident inc = findIncident(ids[i]);
            if (inc.getStatus() != IncidentStatus.REPORTED) continue;

            Unit best = null;
            int bestDist = Integer.MAX_VALUE;

            for (int j = 0; j < unitCount; j++) {
                Unit u = units[j];
                if (!u.canHandle(inc.getType())) continue;
                if (u.getStatus() != UnitStatus.IDLE) continue;

                int dist = Math.abs(u.getX() - inc.getX()) + Math.abs(u.getY() - inc.getY());

                boolean better = false;
                if (best == null) {
                    better = true;
                } else if (dist < bestDist) {
                    better = true;
                } else if (dist == bestDist && u.getId() < best.getId()) {
                    better = true;
                } else if (dist == bestDist && u.getId() == best.getId()
                        && u.getHomeStationId() < best.getHomeStationId()) {
                    better = true;
                }

                if (better) {
                    best = u;
                    bestDist = dist;
                }
            }

            if (best != null) {
                best.setStatus(UnitStatus.EN_ROUTE);
                best.setAssignedIncidentId(inc.getId());
                inc.setStatus(IncidentStatus.DISPATCHED);
                inc.setAssignedUnitId(best.getId());
            }
        }
    }

    /**
     * Advances the simulation by one tick.
     *
     * <p>Updates are applied in this exact order:
     * <ol>
     *   <li>Tick counter increments by 1.</li>
     *   <li>All EN_ROUTE units move one step toward their incident (ascending unitId order).</li>
     *   <li>Units that have reached their incident location become AT_SCENE;
     *       the incident becomes IN_PROGRESS and the on-scene countdown begins.</li>
     *   <li>AT_SCENE units' countdown decrements by 1 (ascending incidentId order).</li>
     *   <li>Incidents whose countdown reaches 0 become RESOLVED;
     *       their unit is released to IDLE at its current location.</li>
     * </ol>
     *
     * <p>This method never throws.
     */
    @Override
    public void tick() {
        currentTick++;

        // Step 1: Move all EN_ROUTE units (ascending unitId order)
        int[] orderedUnitIds = getUnitIds();
        for (int i = 0; i < orderedUnitIds.length; i++) {
            Unit u = findUnit(orderedUnitIds[i]);
            if (u.getStatus() != UnitStatus.EN_ROUTE) continue;
            Incident inc = findIncident(u.getAssignedIncidentId());
            moveUnit(u, inc.getX(), inc.getY());
        }

        // Step 2: Check arrivals — all movement must finish before any arrival is processed
        for (int i = 0; i < orderedUnitIds.length; i++) {
            Unit u = findUnit(orderedUnitIds[i]);
            if (u.getStatus() != UnitStatus.EN_ROUTE) continue;
            Incident inc = findIncident(u.getAssignedIncidentId());
            if (u.getX() == inc.getX() && u.getY() == inc.getY()) {
                u.setStatus(UnitStatus.AT_SCENE);
                inc.setStatus(IncidentStatus.IN_PROGRESS);
                inc.setTicksRemaining(u.getTicksToResolve());
            }
        }

        // Step 3: Decrement on-scene countdowns and resolve completed incidents
        // (ascending incidentId order)
        int[] orderedIncidentIds = getIncidentIds();
        for (int i = 0; i < orderedIncidentIds.length; i++) {
            Incident inc = findIncident(orderedIncidentIds[i]);
            if (inc.getStatus() != IncidentStatus.IN_PROGRESS) continue;
            inc.setTicksRemaining(inc.getTicksRemaining() - 1);
            if (inc.getTicksRemaining() <= 0) {
                inc.setStatus(IncidentStatus.RESOLVED);
                Unit u = findUnit(inc.getAssignedUnitId());
                if (u != null) {
                    u.setStatus(UnitStatus.IDLE);
                    u.setAssignedIncidentId(-1);
                }
            }
        }
    }

    /**
     * Returns a full snapshot of the simulation state as a formatted string.
     *
     * <p>Output format:
     * <pre>
     * TICK=&lt;n&gt;
     * STATIONS=&lt;n&gt; UNITS=&lt;n&gt; INCIDENTS=&lt;n&gt; OBSTACLES=&lt;n&gt;
     * INCIDENTS
     * I#1 TYPE=... SEV=... LOC=(...) STATUS=... UNIT=...
     * ...
     * UNITS
     * U#1 TYPE=... HOME=... LOC=(...) STATUS=... INCIDENT=...[ WORK=...]
     * ...
     * </pre>
     *
     * <p>Incidents and units are listed in ascending ID order.
     * This method never throws.
     *
     * @return the formatted status string
     */
    @Override
    public String getStatus() {
        StringBuilder sb = new StringBuilder();

        sb.append("TICK=").append(currentTick).append("\n");
        sb.append("STATIONS=").append(stationCount)
                .append(" UNITS=").append(unitCount)
                .append(" INCIDENTS=").append(incidentCount)
                .append(" OBSTACLES=").append(map.countObstacles()).append("\n");

        sb.append("INCIDENTS\n");
        for (int id : getIncidentIds()) {
            sb.append(formatIncident(findIncident(id))).append("\n");
        }

        sb.append("UNITS\n");
        for (int id : getUnitIds()) {
            sb.append(formatUnit(findUnit(id))).append("\n");
        }

        return sb.toString();
    }

    // ---------------------------------------------------------------
    // Private utility
    // ---------------------------------------------------------------

    /**
     * Sorts an int array in ascending order using bubble sort.
     * Used to satisfy the specification's deterministic ordering requirements.
     *
     * @param arr the array to sort in-place
     */
    private void sortAscending(int[] arr) {
        for (int i = 0; i < arr.length - 1; i++) {
            for (int j = 0; j < arr.length - 1 - i; j++) {
                if (arr[j] > arr[j + 1]) {
                    int tmp = arr[j];
                    arr[j] = arr[j + 1];
                    arr[j + 1] = tmp;
                }
            }
        }
    }
}
