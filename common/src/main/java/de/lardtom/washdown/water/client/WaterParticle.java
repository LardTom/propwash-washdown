package de.lardtom.washdown.water.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

public final class WaterParticle extends SingleQuadParticle {
    public enum Kind {
        SPRAY,
        SPLASH,
        DRIP
    }

    static final double SCALE_FROM = 8.0;
    static final double SCALE_PER_BLOCK = 16.0;
    static final double MAX_SCALE = 3.0;

    private final SpriteSet sprites;
    private final Kind kind;
    private final float peak;
    private final float grow;

    WaterParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites, Kind kind, float r, float g,
                  float b, RandomSource random) {
        super(level, x, y, z, sprites.get(random));
        this.sprites = sprites;
        this.kind = kind;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.setColor(r, g, b);
        this.setSize(0.05F, 0.05F);
        switch (kind) {
            case SPRAY -> {
                this.lifetime = 6 + random.nextInt(6);
                this.gravity = 0.12F;
                this.friction = 0.86F;
                this.quadSize = 0.06F + random.nextFloat() * 0.05F;
                this.peak = 0.55F;
                this.grow = 2.4F;
                this.hasPhysics = true;
            }
            case SPLASH -> {
                this.lifetime = 5 + random.nextInt(5);
                this.gravity = 0.6F;
                this.friction = 0.9F;
                this.quadSize = 0.05F + random.nextFloat() * 0.04F;
                this.peak = 0.8F;
                this.grow = 1.2F;
                this.hasPhysics = true;
            }
            default -> {
                this.lifetime = 30 + random.nextInt(30);
                this.gravity = 0.02F;
                this.friction = 0.96F;
                this.quadSize = 0.04F + random.nextFloat() * 0.03F;
                this.peak = 0.85F;
                this.grow = 1.0F;
                this.hasPhysics = false;
            }
        }
        this.alpha = this.peak;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.removed) {
            return;
        }
        this.setSpriteFromAge(this.sprites);
        float t = (float) this.age / this.lifetime;
        this.alpha = this.peak * (1.0F - t * t);
        if (this.kind != Kind.DRIP) {
            FluidState fluid = this.level.getFluidState(BlockPos.containing(this.x, this.y, this.z));
            if (!fluid.isEmpty() && this.yd < 0.0) {
                this.remove();
            }
        }
    }

    @Override
    public float getQuadSize(float partialTick) {
        float t = Math.min(1.0F, (this.age + partialTick) / this.lifetime);
        return this.quadSize * (1.0F + (this.grow - 1.0F) * t) * distanceScale(Minecraft.getInstance().gameRenderer.mainCamera().position(), this.x, this.y,
                this.z);
    }

    static float distanceScale(Vec3 camera, double x, double y, double z) {
        double d = Math.sqrt(camera.distanceToSqr(x, y, z));
        return (float) Math.clamp(1.0 + (d - SCALE_FROM) / SCALE_PER_BLOCK, 1.0, MAX_SCALE);
    }

    @Override
    protected SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    public record SprayProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType options, ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                                       RandomSource random) {
            return new WaterParticle(level, x, y, z, xd, yd, zd, this.sprites, Kind.SPRAY, 0.86F, 0.93F, 1.0F, random);
        }
    }

    public record SplashProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType options, ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                                       RandomSource random) {
            return new WaterParticle(level, x, y, z, xd, yd, zd, this.sprites, Kind.SPLASH, 0.9F, 0.95F, 1.0F, random);
        }
    }

    public record DripProvider(SpriteSet sprites) implements ParticleProvider<ColorParticleOption> {
        @Override
        public Particle createParticle(ColorParticleOption options, ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                                       RandomSource random) {
            return new WaterParticle(level, x, y, z, xd, yd, zd, this.sprites, Kind.DRIP, options.getRed(), options.getGreen(), options.getBlue(),
                    random);
        }
    }
}
