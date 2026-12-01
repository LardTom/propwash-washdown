package de.lardtom.washdown.water;

import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.water.WaterPhysics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PumpBlockEntity extends BlockEntity {
    public static final double REACH = 8.0;
    public static final double SYNC_LITERS = 0.5;
    public static final int REFILL_COOLDOWN = 20;

    private int pressure = WaterPhysics.PUMP_DEFAULT;
    private double water = -1.0;
    private double used;
    private double synced = Double.NaN;
    private double syncedUsed;
    private long lastRefill = Long.MIN_VALUE / 2;

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(WaterRegistry.pumpEntity(), pos, state);
    }

    public int limit() {
        return WashdownRules.waterLimit(this.level);
    }

    public boolean unlimited() {
        return this.limit() == 0;
    }

    public double water() {
        int limit = this.limit();
        if (limit == 0) {
            return Double.POSITIVE_INFINITY;
        }
        if (this.water < 0.0 || this.water > limit) {
            this.water = this.water < 0.0 ? limit : Math.min(this.water, limit);
        }
        return this.water;
    }

    public boolean empty() {
        return !this.unlimited() && this.water() <= 1.0e-6;
    }

    public double used() {
        return this.used;
    }

    public int pressure() {
        return this.pressure;
    }

    public double draw(double liters) {
        if (liters <= 0.0) {
            return 0.0;
        }
        double drawn;
        if (this.unlimited()) {
            drawn = liters;
        } else {
            drawn = Math.min(liters, this.water());
            this.water -= drawn;
        }
        this.used += drawn;
        this.setChanged();
        double now = this.unlimited() ? -1.0 : this.water;
        if (Double.isNaN(this.synced) || Math.abs(now - this.synced) >= SYNC_LITERS || now <= 1.0e-6 && this.synced > 1.0e-6
                || this.used - this.syncedUsed >= SYNC_LITERS) {
            this.sync();
        }
        return drawn;
    }

    public boolean refill(long gameTime) {
        if (gameTime - this.lastRefill < REFILL_COOLDOWN && gameTime >= this.lastRefill) {
            return false;
        }
        this.lastRefill = gameTime;
        this.water = this.limit();
        this.sync();
        return true;
    }

    public void setPressure(int bar) {
        int stepped = Math.round(bar / (float) WaterPhysics.PUMP_STEP) * WaterPhysics.PUMP_STEP;
        this.pressure = Mth.clamp(stepped, WaterPhysics.PUMP_MIN, WaterPhysics.PUMP_MAX);
        this.sync();
    }

    public Vec3 outlet() {
        return PumpBlock.outlet(this.getBlockState(), this.worldPosition);
    }

    public void sync() {
        this.setChanged();
        this.synced = this.unlimited() ? -1.0 : this.water();
        this.syncedUsed = this.used;
        if (this.level instanceof ServerLevel server && !this.isRemoved()) {
            BlockState state = this.getBlockState();
            server.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.pressure = Mth.clamp(input.getIntOr("Pressure", WaterPhysics.PUMP_DEFAULT), WaterPhysics.PUMP_MIN, WaterPhysics.PUMP_MAX);
        this.water = input.getDoubleOr("Water", -1.0);
        this.used = Math.max(0.0, input.getDoubleOr("Used", 0.0));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Pressure", this.pressure);
        output.putDouble("Water", this.water);
        output.putDouble("Used", this.used);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveCustomOnly(registries);
    }
}
