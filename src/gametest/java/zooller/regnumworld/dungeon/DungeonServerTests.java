package zooller.regnumworld.dungeon;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerPlayer;

public final class DungeonServerTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void oldWorldKeepsRecoveryWithoutGenerationCommands(GameTestHelper helper) {
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        var root = dispatcher.getRoot().getChild("regnum");
        helper.assertTrue(root != null && root.getChild("dungeon") == null && root.getChild("rewards") != null,
            "Old reward recovery is available without dungeon administration");
        helper.assertTrue(root.getChild("reload") == null && root.getChild("info") == null,
            "Regnum World must not collide with Nations on /regnum reload or /regnum info");
        var worldNode = root.getChild("world");
        helper.assertTrue(worldNode != null && worldNode.getChild("reload") != null && worldNode.getChild("info") != null,
            "Regnum World exposes /regnum world reload and /regnum world info");
        var rw = dispatcher.getRoot().getChild("rw");
        helper.assertTrue(rw != null && rw.getChild("reload") != null && rw.getChild("info") != null,
            "Regnum World preserves /rw reload and /rw info aliases");
        var id = zooller.regnumworld.RegnumWorld.id("forgotten_iron");
        helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id),
            "Existing dungeon inventory IDs still resolve");
        helper.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void lootSnapshotAndOptionalEconomyReceiptsAreStable(GameTestHelper h) throws Exception {
        var server=h.getLevel().getServer();var claim=new net.minecraft.nbt.CompoundTag();
        claim.putUUID("Player",java.util.UUID.randomUUID());
        var loot=java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,2));
        DungeonMailbox.freeze(server,claim,loot);
        var retried=DungeonMailbox.freeze(server,claim,java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT,64)));
        h.assertTrue(retried.size()==1&&retried.getFirst().is(net.minecraft.world.item.Items.DIAMOND)&&retried.getFirst().getCount()==2,"Actual loot must be frozen before delivery");
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("regnum-economy")) {
            var player = h.makeMockServerPlayerInLevel();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                    new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),
                    player, net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false));
            h.assertTrue(server.getPlayerList().getPlayer(player.getUUID()) == player, "The recipient must be online");
            var balance = Class.forName("dev.regnum.economy.money.CoinBalances").getMethod("get", ServerPlayer.class);
            var dungeon = new DungeonData.Dungeon("mine", h.getLevel().dimension().location().toString(),
                    -8192, 64, -8192);
            var data = DungeonData.get(server);
            data.register(dungeon);
            claim.putUUID("Player", player.getUUID());
            claim.putInt("RewardVersion", 1);
            claim.putLong("Coins", 10L);
            dungeon.pending.add(claim);
            try {
                player.inventoryMenu.getCraftSlots().setItem(0, new net.minecraft.world.item.ItemStack(Blocks.DIRT));
                DungeonMailbox.deliverViaEconomy(player, dungeon, dungeon.pending.getFirst());
                h.assertTrue(dungeon.pending.contains(claim) && (long) balance.invoke(null, player) == 0
                                && !player.inventoryMenu.getCraftSlots().isEmpty(),
                        "A deferred reward preserves the claim, the wallet and the crafting grid");
                player.inventoryMenu.getCraftSlots().clearContent();

                DungeonMailbox.deliverViaEconomy(player, dungeon, dungeon.pending.getFirst());
                h.assertTrue(dungeon.pending.isEmpty() && (long) balance.invoke(null, player) == 10
                                && player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 2,
                        "World must credit the correct Economy wallet and deliver the frozen loot");

                dungeon.pending.add(claim);
                for (int slot = 0; slot < 36; slot++) {
                    player.getInventory().setItem(slot, new net.minecraft.world.item.ItemStack(Blocks.COBBLESTONE, 64));
                }
                h.assertFalse(DungeonMailbox.canFit(player, retried), "Standalone capacity check rejects a full inventory");
                DungeonMailbox.deliverViaEconomy(player, dungeon, dungeon.pending.getFirst());
                h.assertTrue(dungeon.pending.isEmpty() && (long) balance.invoke(null, player) == 10,
                        "A stale copy of a paid claim clears even after the inventory fills");

                var nextClaim = claim.copy();
                nextClaim.putLong("Cycle", 1L);
                dungeon.pending.add(nextClaim);
                DungeonMailbox.deliverViaEconomy(player, dungeon, dungeon.pending.getFirst());
                h.assertTrue(dungeon.pending.contains(nextClaim) && (long) balance.invoke(null, player) == 10
                                && player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 0,
                        "A full inventory defers new loot and rolls back the wallet credit");

                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                DungeonMailbox.deliverViaEconomy(player, dungeon, dungeon.pending.getFirst());
                h.assertTrue(dungeon.pending.contains(nextClaim) && (long) balance.invoke(null, player) == 10,
                        "Creative inventory overflow cannot discard loot and acknowledge a receipt");

                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(
                        net.minecraft.world.item.Items.DIAMOND, 63));
                DungeonMailbox.deliverViaEconomy(player, dungeon, dungeon.pending.getFirst());
                h.assertTrue(dungeon.pending.contains(nextClaim) && (long) balance.invoke(null, player) == 10
                                && player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 63,
                        "A partial stack has to remain unchanged when the full reward will not fit");

                player.getInventory().setItem(1, net.minecraft.world.item.ItemStack.EMPTY);
                DungeonMailbox.deliverViaEconomy(player, dungeon, dungeon.pending.getFirst());
                h.assertTrue(dungeon.pending.isEmpty() && (long) balance.invoke(null, player) == 20
                                && player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 65,
                        "After making room, the full reward is paid exactly once");
            } finally {
                data.remove(dungeon);
            }
        }
        h.succeed();
    }
}
