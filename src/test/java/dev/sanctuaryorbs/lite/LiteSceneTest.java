package dev.sanctuaryorbs.lite;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;

class LiteSceneTest {
    private static final BlockPos ORIGIN = new BlockPos(-80, 62, 101);
    private static LiteScene cabin;

    @BeforeAll
    static void setup() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var plan =
                LitePlan.read(
                        LiteSceneTest.class.getResourceAsStream(
                                "/assets/sanctuary_orbs/blueprints/cabin.litematic"));
        cabin = new LiteScene("Cabin", plan);
        cabin.resolve();
    }

    @Test
    void bundledCabinUsesRealBlockStatesAndRotatesDoors() {
        assertEquals(287, cabin.plan.size());
        assertEquals(0, cabin.unknown);
        assertEquals(0, cabin.inexact);
        var pos =
                List.of(
                        ORIGIN.offset(4, 1, 1), ORIGIN.offset(7, 1, 4),
                        ORIGIN.offset(4, 1, 7), ORIGIN.offset(1, 1, 4));
        var facing = List.of(Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST);
        for (int r = 0; r < 4; r++) {
            var frame = cabin.compare(ORIGIN, ORIGIN, r, 2, p -> Blocks.AIR.defaultBlockState());
            var door = pos.get(r);
            var state =
                    frame.cells().stream()
                            .filter(c -> c.pos().equals(door))
                            .findFirst()
                            .orElseThrow()
                            .state();
            assertTrue(state.is(Blocks.SPRUCE_DOOR));
            assertEquals(facing.get(r), state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        }
    }

    @Test
    void rotatedRectangularPlanKeepsItsNorthwestAnchorAndInverse() throws IOException {
        var plan = LitePlanTest.multiRegion(7);
        var placement = new LiteScene("rect", plan);
        placement.resolve();
        for (int r = 0; r < 4; r++) {
            assertEquals(r % 2 == 0 ? 13 : 7, placement.width(r));
            assertEquals(r % 2 == 0 ? 7 : 13, placement.length(r));
            for (int i = 0; i < plan.size(); i++) {
                var world = placement.at(i, ORIGIN, r);
                assertEquals(
                        new BlockPos(plan.x(i), plan.y(i), plan.z(i)),
                        placement.local(world, ORIGIN, r));
            }
        }
        var rotated = placement.compare(ORIGIN, ORIGIN, 1, 0, p -> Blocks.AIR.defaultBlockState());
        assertEquals(
                Direction.Axis.Z,
                rotated.cells().getFirst().state().getValue(BlockStateProperties.AXIS));
    }

    @Test
    void layersAreOneBasedAndSharedFacesAreSuppressed() {
        var base = cabin.compare(ORIGIN, ORIGIN, 0, 1, p -> Blocks.AIR.defaultBlockState());
        assertEquals(81, base.missing());
        assertTrue(base.cells().stream().allMatch(c -> c.pos().getY() == ORIGIN.getY()));
        var center =
                base.cells().stream()
                        .filter(c -> c.pos().equals(ORIGIN.offset(4, 0, 4)))
                        .findFirst()
                        .orElseThrow();
        assertEquals(4, Integer.bitCount(center.hiddenFaces()));
        assertFalse(base.clipped());
    }

    @Test
    void hidesMatchesHighlightsWrongFacingAndIgnoresUnloadedPositions() {
        var wanted = new HashMap<BlockPos, BlockState>();
        var all = cabin.compare(ORIGIN, ORIGIN, 0, 0, p -> Blocks.AIR.defaultBlockState());
        assertEquals(287, all.missing());
        for (var cell : all.cells()) wanted.put(cell.pos(), cell.state());
        var complete = cabin.compare(ORIGIN, ORIGIN, 0, 0, wanted::get);
        assertEquals(287, complete.correct());
        assertTrue(complete.cells().isEmpty());
        var door = ORIGIN.offset(4, 1, 1);
        wanted.put(
                door,
                wanted.get(door).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        wanted.put(ORIGIN, Blocks.AIR.defaultBlockState());
        wanted.remove(ORIGIN.offset(0, 0, 1));
        var result = cabin.compare(ORIGIN, ORIGIN, 0, 0, wanted::get);
        assertEquals(284, result.correct());
        assertEquals(1, result.missing());
        assertEquals(1, result.wrong());
        assertEquals(
                door,
                result.cells().stream()
                        .filter(LiteRender.Cell::wrong)
                        .findFirst()
                        .orElseThrow()
                        .pos());
        var far =
                cabin.compare(
                        ORIGIN, ORIGIN.offset(200, 0, 0), 0, 0, p -> fail("Distant world query"));
        assertTrue(far.cells().isEmpty());
    }
}
