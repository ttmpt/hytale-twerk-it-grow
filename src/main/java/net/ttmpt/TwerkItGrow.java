package net.ttmpt;

import com.hypixel.hytale.builtin.adventure.farming.states.FarmingBlock;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.packets.player.ClientMovement;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.handlers.game.GamePacketHandler;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockComponentChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.Config;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import javax.annotation.Nonnull;

public class TwerkItGrow extends JavaPlugin {

    private Random random = new Random();
    private Map<Integer, Boolean> players = new HashMap<>();

    private final Config<TwerkItGrowConfig> config;

    public TwerkItGrow(@Nonnull JavaPluginInit init) {
        super(init);
        config = withConfig("TwerkItGrow", TwerkItGrowConfig.CODEC);
    }

    @Override
    protected void setup() {
        super.setup();
        this.config.save();
        PacketAdapters.registerInbound(this::packetHandler);
    }

    void packetHandler(PacketHandler handler, Packet packet) {
        if (packet instanceof ClientMovement movementPacket) {
            if (handler instanceof GamePacketHandler gamePacketHandler) {
                if (movementPacket.movementStates == null) {
                    return;
                }

                final boolean crouching = movementPacket.movementStates.crouching;

                final PlayerRef playerRef = gamePacketHandler.getPlayerRef();
                final Ref<EntityStore> ref = playerRef.getReference();
                final Store<EntityStore> store = ref.getStore();
                final World world = store.getExternalData().getWorld();

                world.execute(() -> {
                    Player player = store.getComponent(ref, Player.getComponentType());
                    TransformComponent playerTransform = store.getComponent(ref, TransformComponent.getComponentType());
                    if (playerTransform == null) {
                        return;
                    }

                    Vector3d playerPos = playerTransform.getPosition();

                    boolean wasCrouching = players.getOrDefault(player.hashCode(), false);
                    if (crouching && !wasCrouching) {
                        int x = (int) playerPos.getX();
                        int y = (int) playerPos.getY();
                        int z = (int) playerPos.getZ();

                        updateNearbyCrops(world, x, y, z);
                    }

                    players.put(player.hashCode(), crouching);
                });
            }
        }
    }

    void updateNearbyCrops(World world, int x, int y, int z) {
        int growRadius = config.get().getGrowRadius();
        double growChance = config.get().getGrowChance();

        int areaSize = (int) Math.pow(2 * growRadius + 1, 3);
        double totalChance = (((double) areaSize) * growChance);

        int numIterations = (int) totalChance;
        if (numIterations == 0) {
            if (Math.random() < totalChance) {
                numIterations++;
            }
        }

        for (int i = 0; i < numIterations; i++) {
            int dx = random.nextInt(2 * growRadius + 1) - growRadius;
            int dy = random.nextInt(2 * growRadius + 1) - growRadius;
            int dz = random.nextInt(2 * growRadius + 1) - growRadius;
            incrementCropStage(world, new Vector3i(x + dx, y + dy, z + dz));
        }
    }

    void incrementCropStage(World world, Vector3i cropCoord) {
        long chunkIndex = ChunkUtil.indexChunkFromBlock(cropCoord.x, cropCoord.z);
        Ref<ChunkStore> chunkRef = world.getChunkStore().getChunkReference(chunkIndex);
        if (chunkRef == null || !chunkRef.isValid()) {
            return;
        }

        Store<ChunkStore> store = world.getChunkStore().getStore();
        BlockComponentChunk blockComponentChunk = store.getComponent(chunkRef, BlockComponentChunk.getComponentType());
        if (blockComponentChunk == null) {
            return;
        }

        int blockIndexInColumn = ChunkUtil.indexBlockInColumn(cropCoord.x, cropCoord.y, cropCoord.z);
        Ref<ChunkStore> farmingBlockRef = blockComponentChunk.getEntityReference(blockIndexInColumn);
        if (farmingBlockRef == null || !farmingBlockRef.isValid()) {
            return;
        }

        FarmingBlock farmingBlock = store.getComponent(farmingBlockRef, FarmingBlock.getComponentType());
        if (farmingBlock == null) {
            return;
        }

        WorldChunk worldChunk = store.getComponent(chunkRef, WorldChunk.getComponentType());
        if (worldChunk == null) {
            return;
        }

        BlockType blockType = worldChunk.getBlockType(cropCoord);
        if (blockType == null || blockType.getFarming() == null || blockType.getFarming().getStages() == null) {
            return;
        }

        String currentStageSet = farmingBlock.getCurrentStageSet();
        var stages = blockType.getFarming().getStages().get(currentStageSet);
        if (stages == null || stages.length == 0) {
            return;
        }

        int stage = (int) farmingBlock.getGrowthProgress() + 1;
        stage = Math.max(0, Math.min(stage, stages.length - 1));

        Instant gameTime = world.getEntityStore().getStore()
            .getResource(WorldTimeResource.getResourceType())
            .getGameTime();

        int previousStage = (int) farmingBlock.getGrowthProgress();
        farmingBlock.setGrowthProgress(stage);
        farmingBlock.setLastTickGameTime(gameTime);
        farmingBlock.setGeneration(farmingBlock.getGeneration() + 1);

        Ref<ChunkStore> sectionRef = world.getChunkStore()
            .getChunkSectionReference(
                ChunkUtil.chunkCoordinate(cropCoord.x),
                ChunkUtil.chunkCoordinate(cropCoord.y),
                ChunkUtil.chunkCoordinate(cropCoord.z)
            );

        if (sectionRef != null && sectionRef.isValid()) {
            BlockSection blockSection = store.getComponent(sectionRef, BlockSection.getComponentType());
            if (blockSection != null) {
                blockSection.scheduleTick(
                    ChunkUtil.indexBlock(cropCoord.x, cropCoord.y, cropCoord.z),
                    gameTime
                );
            }

            stages[stage].apply(store, sectionRef, farmingBlockRef, cropCoord.x, cropCoord.y, cropCoord.z, 
                               previousStage > 0 && previousStage < stages.length ? stages[previousStage - 1] : null);
        }

        var blockChunk = store.getComponent(chunkRef, com.hypixel.hytale.server.core.universe.world.chunk.BlockChunk.getComponentType());
        if (blockChunk != null) {
            blockChunk.markNeedsSaving();
        }

        worldChunk.setTicking(cropCoord.x, cropCoord.y, cropCoord.z, true);
    }
}
