package de.lardtom.washdown.dirt;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class DirtClump extends ThrowableProjectile {
    public static final int MAX_AGE = 200;
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(DirtClump.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SIZE = SynchedEntityData.defineId(DirtClump.class, EntityDataSerializers.BYTE);

    private int amount = CannonSettings.DEFAULT_AMOUNT;

    public DirtClump(EntityType<? extends DirtClump> type, Level level) {
        super(type, level);
    }

    public DirtClump(Level level, LivingEntity owner, CannonSettings settings) {
        this(DirtRegistry.clump(), level);
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY() - 0.15, owner.getZ());
        this.apply(settings);
    }

    public void apply(CannonSettings settings) {
        this.entityData.set(KIND, (byte) settings.kind().code());
        this.entityData.set(SIZE, (byte) settings.size().ordinal());
        this.amount = settings.amount();
    }

    public CannonSettings settings() {
        return new CannonSettings(this.kind(), this.size(), this.amount);
    }

    public DirtKind kind() {
        return DirtKind.byCode(this.entityData.get(KIND));
    }

    public CannonSettings.Size size() {
        return CannonSettings.Size.byIndex(this.entityData.get(SIZE));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, (byte) 0);
        builder.define(SIZE, (byte) CannonSettings.Size.MEDIUM.ordinal());
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide() && this.tickCount > MAX_AGE) {
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (this.level() instanceof ServerLevel server) {
            Vec3 point = hit.getLocation();
            DirtServer.splat(server, point, hit.getDirection(), this.kind(), this.size().radius(), this.amount, server.getRandom().nextLong());
            server.playSound(null, point.x, point.y, point.z, DirtRegistry.splatSound(), SoundSource.PLAYERS, 0.8F,
                    0.8F + server.getRandom().nextFloat() * 0.35F);
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (this.level() instanceof ServerLevel server) {
            Vec3 point = hit.getLocation();
            float scale = 0.8F + this.size().clump() * 3.0F;
            server.sendParticles(new DustParticleOptions(this.kind().color(), scale), point.x, point.y, point.z, 6 + this.size().ordinal() * 6,
                    0.12, 0.12, 0.12, 0.02);
            this.discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Kind", this.kind().id());
        output.putString("Size", this.size().id());
        output.putInt("Amount", this.amount);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        DirtKind kind = DirtKind.byId(input.getStringOr("Kind", DirtKind.DIRT.id()));
        this.apply(new CannonSettings(kind == null ? DirtKind.DIRT : kind, CannonSettings.Size.byId(input.getStringOr("Size", "medium")),
                input.getIntOr("Amount", CannonSettings.DEFAULT_AMOUNT)));
    }
}
