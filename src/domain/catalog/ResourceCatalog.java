package domain.catalog;

import domain.Resource;
import domain.ResourceType;
import java.util.ArrayList;
import java.util.List;

// The predefined rooms, equipment and human roles that medical services can need
public class ResourceCatalog extends Catalog<Resource> {
    private List<Resource> resources = new ArrayList<>();

    @Override
    protected List<Resource> items() {
        return resources;
    }

    // The list the system comes with
    public static List<Resource> predefinedResources() {
        List<Resource> list = new ArrayList<>();
        list.add(new Resource(ResourceType.ROOM, "Examination room 1"));
        list.add(new Resource(ResourceType.ROOM, "Examination room 2"));
        list.add(new Resource(ResourceType.ROOM, "Examination room 3"));
        list.add(new Resource(ResourceType.ROOM, "Procedure room"));
        list.add(new Resource(ResourceType.EQUIPMENT, "ECG machine"));
        list.add(new Resource(ResourceType.EQUIPMENT, "Ultrasound machine"));
        list.add(new Resource(ResourceType.EQUIPMENT, "X-ray machine"));
        list.add(new Resource(ResourceType.EQUIPMENT, "Dermatoscope"));
        list.add(new Resource(ResourceType.HUMAN_ROLE, "Nurse"));
        list.add(new Resource(ResourceType.HUMAN_ROLE, "Medical assistant"));
        return list;
    }
}
