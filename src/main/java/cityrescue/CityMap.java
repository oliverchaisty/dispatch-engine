package cityrescue;

import cityrescue.exceptions.InvalidLocationException;

/**
 * Represents the 2D grid map of the city.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Storing the grid dimensions (width and height).</li>
 *   <li>Tracking which cells are blocked by obstacles.</li>
 *   <li>Providing bounds-checking and obstacle queries.</li>
 * </ul>
 *
 * <p>All grid coordinates are 0-based. A location (x, y) is in bounds
 * if and only if {@code 0 <= x < width} and {@code 0 <= y < height}.
 */
public class CityMap {

    private final int width;
    private final int height;
    private final boolean[][] blocked;

    /**
     * Constructs a new CityMap with the given dimensions.
     * All cells start unblocked.
     *
     * @param width  the number of columns (must be positive)
     * @param height the number of rows (must be positive)
     */
    public CityMap(int width, int height) {
        this.width = width;
        this.height = height;
        this.blocked = new boolean[width][height];
    }

    /**
     * Returns the width (number of columns) of the grid.
     *
     * @return grid width
     */
    public int getWidth() {
        return width;
    }

    /**
     * Returns the height (number of rows) of the grid.
     *
     * @return grid height
     */
    public int getHeight() {
        return height;
    }

    /**
     * Returns whether the given coordinates are within the grid bounds.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @return true if in bounds, false otherwise
     */
    public boolean inBounds(int x, int y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    /**
     * Returns whether the given cell is blocked by an obstacle.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @return true if blocked, false if clear
     */
    public boolean isBlocked(int x, int y) {
        return blocked[x][y];
    }

    /**
     * Returns whether a move to the given cell is legal — i.e. the cell
     * is in bounds and not blocked.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @return true if the cell can be moved into
     */
    public boolean isPassable(int x, int y) {
        return inBounds(x, y) && !blocked[x][y];
    }

    /**
     * Places an obstacle at the given cell, blocking it.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @throws InvalidLocationException if the coordinates are out of bounds
     */
    public void addObstacle(int x, int y) throws InvalidLocationException {
        if (!inBounds(x, y)) throw new InvalidLocationException("Location out of bounds: (" + x + "," + y + ")");
        blocked[x][y] = true;
    }

    /**
     * Removes the obstacle at the given cell, unblocking it.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @throws InvalidLocationException if the coordinates are out of bounds
     */
    public void removeObstacle(int x, int y) throws InvalidLocationException {
        if (!inBounds(x, y)) throw new InvalidLocationException("Location out of bounds: (" + x + "," + y + ")");
        blocked[x][y] = false;
    }

    /**
     * Returns the total number of blocked cells on the grid.
     *
     * @return obstacle count
     */
    public int countObstacles() {
        int count = 0;
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (blocked[x][y]) count++;
            }
        }
        return count;
    }
}
