package dev.sanctuaryorbs.adventure;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Independent coordinates; never inserted into ClientLevel as fake entities. */
public record LocalWaypoint(
        Vec3 position,
        AABB box,
        String label,
        int color,
        boolean tracer,
        boolean distance,
        boolean coordinates,
        int backgroundColor) {
    public static final int DEFAULT_BACKGROUND = 0x80000000;

    public LocalWaypoint(
            Vec3 position,
            AABB box,
            String label,
            int color,
            boolean tracer,
            boolean distance,
            boolean coordinates) {
        this(position, box, label, color, tracer, distance, coordinates, DEFAULT_BACKGROUND);
    }

    public LocalWaypoint(
            Vec3 pos,
            String label,
            int color,
            boolean tracer,
            boolean distance,
            boolean coordinates) {
        this(pos, label, color, tracer, distance, coordinates, DEFAULT_BACKGROUND);
    }

    public LocalWaypoint(
            Vec3 pos,
            String label,
            int color,
            boolean tracer,
            boolean distance,
            boolean coordinates,
            int backgroundColor) {
        this(
                pos,
                new AABB(pos.x - .5, pos.y, pos.z - .5, pos.x + .5, pos.y + 1, pos.z + .5),
                label,
                color,
                tracer,
                distance,
                coordinates,
                backgroundColor);
    }
}
