package cityrescue;

public class Station {
  private int id;
  private String name;
  private int x;
  private int y;
  private int capacity;
  private int[] unitIds;
  private int unitCount;

  public Station(int id, String name, int x, int y, int capacity) {
    this.id = id;
    this.name = name;
    this.x = x;
    this.y = y;
    this.capacity = capacity;
    this.unitIds = new int[50];
    this.unitCount = 0;
  }

  public int getId() { return id; }
  public String getName() { return name; }
  public int getX() { return x; }
  public int getY() { return y; }
  public int getCapacity() { return capacity; }
  public int getUnitCount() { return unitCount; }
  
  public void setCapacity(int capacity) { this.capacity = capacity; }
  
  public boolean hasSpace() { return unitCount < capacity; }
  
  public void addUnit(int unitId) {
	  unitIds[unitCount] = unitId;
	  unitCount++;
  }
  
  public void removeUnit(int unitId) {
	  for (int i = 0; i < unitCount; i++) {
		  if (unitIds[i] == unitId) {
			  for (int j = i; j < unitCount - 1; j++) {
				  unitIds[j] = unitIds[j + 1];
			  }
			  unitCount--;
			  return;
		  }
	  }
	}
}
