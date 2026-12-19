package giaction.client;

import com.eliotlash.mclib.math.Constant;
import com.eliotlash.mclib.math.IValue;
import giaction.GIAction;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animation.Animation;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.EasingType;
import software.bernie.geckolib.core.keyframe.BoneAnimation;
import software.bernie.geckolib.core.keyframe.Keyframe;
import software.bernie.geckolib.core.keyframe.KeyframeStack;
import software.bernie.geckolib.core.keyframe.event.data.CustomInstructionKeyframeData;
import software.bernie.geckolib.core.keyframe.event.data.ParticleKeyframeData;
import software.bernie.geckolib.core.keyframe.event.data.SoundKeyframeData;
import software.bernie.geckolib.model.GeoModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class CommonPlayerRig extends GeoModel<CommonPlayerMotion> {
    private static final ResourceLocation RIG =
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "geo/player/common.geo.json");
    private static final ResourceLocation LIGHT = ResourceLocation.fromNamespaceAndPath(
            GIAction.MOD_ID, "animations/characters/traveler_light/skills.animation.json");
    private static final ResourceLocation SWORD_COMMON_1 = ResourceLocation.fromNamespaceAndPath(
            GIAction.MOD_ID, "animations/attack/sword_common_1.animation.json");
    private static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "animations/player/common.animation.json");
    private static final String CLIMB_UP = "animation.player.common.climb_up";
    private static final String CLIMB_DOWN = "animation.player.common.climb_down";
    static final CommonPlayerRig INSTANCE = new CommonPlayerRig();

    private final Map<Animation, Animation> mirrored = new WeakHashMap<>();
    private Animation climbUp;
    private Animation climbDown;

    private CommonPlayerRig() {}

    public static boolean animates(Player player) {
        var motion = CommonPlayerMotion.get(player);
        return motion != null && ClientActionMotion.animates(player) && !motion.usesVanillaPose(player);
    }

    public static void apply(PlayerModel<?> model, Player player, float stride, float strength, float age) {
        var motion = CommonPlayerMotion.get(player);
        animate(motion, player, stride, strength, age);

        Matrix4f root = applyParent(new Matrix4f(), INSTANCE.bone("root"));
        Matrix4f torso = applyParent(new Matrix4f(root), INSTANCE.bone("torso"));
        var part = new Matrix4f();
        var vector = new Vector3f();
        applyPart(model.head, INSTANCE.bone("head"), torso, part, vector, motion.keepsHeadForward());
        applyPart(model.body, INSTANCE.bone("body"), torso, part, vector, false);
        applyPart(model.rightArm, INSTANCE.bone("right_arm"), torso, part, vector, false);
        applyPart(model.leftArm, INSTANCE.bone("left_arm"), torso, part, vector, false);
        applyPart(model.rightLeg, INSTANCE.bone("right_leg"), root, part, vector, false);
        applyPart(model.leftLeg, INSTANCE.bone("left_leg"), root, part, vector, false);
        float kneeWeight = motion.kneeWeight(Mth.clamp(age - player.tickCount, 0, 1));
        if (kneeWeight > 0) {
            GliderKnee.setBend(model.rightLeg, -INSTANCE.bone("right_knee").getRotX() * kneeWeight);
            GliderKnee.setBend(model.leftLeg, -INSTANCE.bone("left_knee").getRotX() * kneeWeight);
        }

        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    static GliderBones gliderBones(Player player, float stride, float strength, float age) {
        var motion = CommonPlayerMotion.get(player);
        if (motion == null || !motion.displaysGlider() || !ClientActionMotion.animates(player)) {
            return null;
        }
        animate(motion, player, stride, strength, age);
        if (!motion.gliderUnfolding()) {
            return null;
        }
        return new GliderBones(motion, INSTANCE.bone("glider"), INSTANCE.bone("glider_right_tie"),
                INSTANCE.bone("glider_left_tie"));
    }

    private static void animate(CommonPlayerMotion motion, Player player, float stride, float strength, float age) {
        float partialTick = Mth.clamp(age - player.tickCount, 0, 1);
        var state = new AnimationState<>(motion, stride, strength, partialTick, strength > 0.05F);
        state.setData(DataTickets.TICK, (double) player.tickCount + partialTick);
        INSTANCE.getBakedModel(RIG);
        INSTANCE.handleAnimations(motion, motion.instance(), state);
    }

    record GliderBones(CommonPlayerMotion motion, GeoBone canopy, GeoBone rightTie, GeoBone leftTie) {}

    private GeoBone bone(String name) {
        return getBone(name).orElseThrow();
    }

    private static Matrix4f applyParent(Matrix4f pose, GeoBone bone) {
        // Vanilla humanoids use Y-down model space with their feet at Y=24.
        float x = -bone.getPivotX();
        float y = 24 - bone.getPivotY();
        float z = bone.getPivotZ();
        return pose.translate(x + bone.getPosX(), y - bone.getPosY(), z + bone.getPosZ())
                .rotateZYX(bone.getRotZ(), -bone.getRotY(), -bone.getRotX())
                .translate(-x, -y, -z);
    }

    private static void applyPart(ModelPart part, GeoBone bone, Matrix4f parent, Matrix4f pose,
                                  Vector3f vector, boolean faceForward) {
        // Use the selected skin model's bind pivot for the wide and slim arm variants.
        var bind = part.getInitialPose();
        pose.set(parent).translate(bind.x + bone.getPosX(), bind.y - bone.getPosY(), bind.z + bone.getPosZ())
                .rotateZYX(bind.zRot + bone.getRotZ(), bind.yRot - bone.getRotY(), bind.xRot - bone.getRotX());
        pose.getTranslation(vector);
        part.setPos(vector.x, vector.y, vector.z);
        if (faceForward) {
            // Cancel the composed head yaw after the torso and hip rotations have been applied.
            pose.rotateLocalY((float) Math.atan2(-pose.m20(), pose.m22()));
        }
        pose.getEulerAnglesZYX(vector);
        part.setRotation(vector.x, vector.y, vector.z);
    }

    @Override
    public ResourceLocation getModelResource(CommonPlayerMotion motion) {
        return RIG;
    }

    @Override
    public ResourceLocation getTextureResource(CommonPlayerMotion motion) {
        return DefaultPlayerSkin.getDefaultSkin();
    }

    @Override
    public ResourceLocation getAnimationResource(CommonPlayerMotion motion) {
        return ANIMATIONS;
    }

    @Override
    public Animation getAnimation(CommonPlayerMotion motion, String name) {
        boolean light = name.startsWith("animation.player.common.traveler_light.");
        if (light || name.startsWith("animation.player.common.sword_common_1.")) {
            var clips = GeckoLibCache.getBakedAnimations().get(light ? LIGHT : SWORD_COMMON_1);
            Animation source = clips == null ? null : clips.getAnimation(name);
            return source == null || !motion.leftHanded() ? source : mirrored.computeIfAbsent(source, CommonPlayerRig::mirror);
        }
        if (!CLIMB_DOWN.equals(name)) {
            return super.getAnimation(motion, name);
        }
        Animation currentClimb = super.getAnimation(motion, CLIMB_UP);
        if (currentClimb != climbUp) {
            climbUp = currentClimb;
            climbDown = currentClimb == null ? null : reverseClimb(currentClimb);
        }
        return climbDown;
    }

    // Mirror the authored tracks before blending, so locomotion on either side stays unmirrored.
    private static Animation mirror(Animation source) {
        var bones = new BoneAnimation[source.boneAnimations().length];
        for (int i = 0; i < bones.length; i++) {
            var bone = source.boneAnimations()[i];
            String name = bone.boneName();
            String target = name.startsWith("right_") ? "left_" + name.substring(6)
                    : name.startsWith("left_") ? "right_" + name.substring(5) : name;
            var r = bone.rotationKeyFrames();
            var p = bone.positionKeyFrames();
            bones[i] = new BoneAnimation(target,
                    new KeyframeStack<>(r.xKeyframes(), negate(r.yKeyframes()), negate(r.zKeyframes())),
                    new KeyframeStack<>(negate(p.xKeyframes()), p.yKeyframes(), p.zKeyframes()),
                    bone.scaleKeyFrames());
        }
        return new Animation(source.name(), source.length(), source.loopType(), bones, source.keyFrames());
    }

    private static List<Keyframe<IValue>> negate(List<Keyframe<IValue>> frames) {
        // Constant rotation values are already radians. Gecko converts expressions from degrees.
        return frames.stream().map(frame -> new Keyframe<IValue>(frame.length(),
                new Constant(-frame.startValue().get()), new Constant(-frame.endValue().get()),
                frame.easingType(), frame.easingArgs())).toList();
    }

    private static Animation reverseClimb(Animation ascent) {
        var original = ascent.boneAnimations();
        var bones = new BoneAnimation[original.length];
        for (int i = 0; i < original.length; i++) {
            var bone = original[i];
            bones[i] = new BoneAnimation(bone.boneName(), reverseTrack(bone.rotationKeyFrames(), ascent.length()),
                    reverseTrack(bone.positionKeyFrames(), ascent.length()), reverseTrack(bone.scaleKeyFrames(), ascent.length()));
        }
        var events = new Animation.Keyframes(new SoundKeyframeData[0], new ParticleKeyframeData[0],
                new CustomInstructionKeyframeData[0]);
        return new Animation(CLIMB_DOWN, ascent.length(), ascent.loopType(), bones, events);
    }

    private static KeyframeStack<Keyframe<IValue>> reverseTrack(KeyframeStack<Keyframe<IValue>> track, double duration) {
        return new KeyframeStack<>(reverseAxis(track.xKeyframes(), duration), reverseAxis(track.yKeyframes(), duration),
                reverseAxis(track.zKeyframes(), duration));
    }

    private static List<Keyframe<IValue>> reverseAxis(List<Keyframe<IValue>> frames, double duration) {
        if (frames.size() <= 1) {
            return frames;
        }
        var reversed = new ArrayList<Keyframe<IValue>>(frames.size());
        var last = frames.get(frames.size() - 1).endValue();
        reversed.add(new Keyframe<>(0, last, last));
        double tail = duration - frames.stream().mapToDouble(Keyframe::length).sum();
        if (tail > 0.000001) {
            reversed.add(new Keyframe<>(tail, last, last));
        }
        for (int i = frames.size() - 1; i >= 0; i--) {
            var frame = frames.get(i);
            if (frame.length() == 0) {
                continue;
            }
            var easing = frame.easingType();
            var args = frame.easingArgs();
            // Geckolib bakes Catmull-Rom segment anchors from neighboring keys. Reverse the baked anchors with the segment.
            if (easing == EasingType.CATMULLROM && args.size() >= 2) {
                args = List.of(args.get(1), args.get(0));
            } else {
                var forwardEasing = easing;
                easing = value -> EasingType.easeOut(forwardEasing.buildTransformer(value));
            }
            reversed.add(new Keyframe<>(frame.length(), frame.endValue(), frame.startValue(), easing, args));
        }
        return reversed;
    }
}
