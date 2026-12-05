package zooller.regnumworld;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class RegnumWorldServerTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void commandsScopedUnderRegnumWorldWithoutArchivedDungeonRemnants(GameTestHelper helper) {
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        var root = dispatcher.getRoot().getChild("regnum");
        helper.assertTrue(root != null && root.getChild("dungeon") == null && root.getChild("rewards") == null,
                "Archived dungeon and reward commands must not be registered");
        helper.assertTrue(root.getChild("reload") == null && root.getChild("info") == null,
                "Regnum World must not collide with Nations on /regnum reload or /regnum info");
        var worldNode = root.getChild("world");
        helper.assertTrue(worldNode != null && worldNode.getChild("reload") != null && worldNode.getChild("info") != null,
                "Regnum World exposes /regnum world reload and /regnum world info");
        var rw = dispatcher.getRoot().getChild("rw");
        helper.assertTrue(rw != null && rw.getChild("reload") != null && rw.getChild("info") != null,
                "Regnum World preserves /rw reload and /rw info aliases");
        helper.assertFalse(BuiltInRegistries.ITEM.containsKey(RegnumWorld.id("forgotten_iron")),
                "Archived dungeon items must not remain registered");
        helper.succeed();
    }
}
