package dev.xiaoye.doraemon.client.minidora;

import com.mojang.blaze3d.vertex.*;
import dev.xiaoye.doraemon.minidora.MiniDoraEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import java.util.*;

/** One pixel sculpture for world and item views; dye affects only the shell. */
public final class MiniDoraModel extends EntityModel<MiniDoraEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.parse("doraemon_gadgets:mini_dora"), "main");
    public static final ResourceLocation TEXTURE = ResourceLocation.parse("forge:textures/white.png");
    private static final List<String> HEAD = List.of("head_shell", "head_white", "head_black", "head_pupils", "head_red", "head_shine", "lamp");
    private static final float[] RED = {.9F, .13F, .17F}, YELLOW = {1, .82F, .14F}, GREEN = {.15F, .64F, .32F};
    private final ModelPart root;
    private final ModelPart[] allParts, headParts, shells, whites, inks, metals;
    private final ModelPart eyeRoot, nose, collar, bell, lamp, radar, cannon, bore;
    private final ModelPart[] feet = new ModelPart[2], sleeves = new ModelPart[2], hands = new ModelPart[2], glints = new ModelPart[2];
    private final ModelPart[][] pupils = new ModelPart[2][];
    private int color = DyeColor.RED.getId();

    public MiniDoraModel(ModelPart root) {
        this.root = root;
        allParts = root.getAllParts().toArray(ModelPart[]::new);
        headParts = HEAD.stream().map(root::getChild).toArray(ModelPart[]::new);
        shells = parts(root, "head_shell", "body_shell", "arm_shell_-1", "arm_shell_1");
        whites = parts(root, "head_white", "head_shine", "white", "arm_white_-1", "arm_white_1", "foot_-1", "foot_1");
        inks = parts(root, "head_black", "head_pupils", "black", "bore");
        metals = parts(root, "radar", "cannon");
        eyeRoot = root.getChild("head_pupils");
        nose = root.getChild("head_red"); collar = root.getChild("blue"); bell = root.getChild("gold");
        lamp = root.getChild("lamp"); radar = root.getChild("radar"); cannon = root.getChild("cannon"); bore = root.getChild("bore");
        for (int i = 0; i < 2; i++) {
            int side = i * 2 - 1;
            feet[i] = root.getChild("foot_" + side);
            sleeves[i] = root.getChild("arm_shell_" + side);
            hands[i] = root.getChild("arm_white_" + side);
            glints[i] = root.getChild("head_shine").getChild("glint_" + side);
            pupils[i] = parts(eyeRoot, "pupil_" + side + "_top", "pupil_" + side + "_middle", "pupil_" + side + "_bottom");
        }
    }
    private static ModelPart[] parts(ModelPart parent, String... names) {
        ModelPart[] result = new ModelPart[names.length];
        for (int i = 0; i < names.length; i++) result[i] = parent.getChild(names[i]);
        return result;
    }

    private static PartDefinition group(PartDefinition parent, String name, float x, float y, float z) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, y, z));
    }
    private static void box(PartDefinition parent, String name, float x, float y, float z, float w, float h, float d) {
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0).addBox(x, y, z, w, h, d), PartPose.ZERO);
    }
    // Adjacent bands have no overlapping outer faces, avoiding the old stacked-cube flicker.
    private static void roundedBox(PartDefinition parent, String name, float x, float y, float z, float w, float h, float d, float step) {
        box(parent, name + "_top", x + step, y, z + step, w - step * 2, step, d - step * 2);
        box(parent, name + "_bottom", x + step, y + h - step, z + step, w - step * 2, step, d - step * 2);
        box(parent, name + "_middle", x + step, y + step, z, w - step * 2, h - step * 2, d);
        box(parent, name + "_left", x, y + step, z + step, step, h - step * 2, d - step * 2);
        box(parent, name + "_right", x + w - step, y + step, z + step, step, h - step * 2, d - step * 2);
    }
    private static void plate(PartDefinition parent, String name, float x, float y, float z, float w, float h, float d, float step) {
        box(parent, name + "_top", x + step, y, z, w - 2 * step, step, d);
        box(parent, name + "_middle", x, y + step, z, w, h - 2 * step, d);
        box(parent, name + "_bottom", x + step, y + h - step, z, w - 2 * step, step, d);
    }
    private static void line(PartDefinition parent, String name, float x1, float y1, float x2, float y2, float z, float width) {
        float dx = x2 - x1, dy = y2 - y1;
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0)
                .addBox(0, -width / 2, 0, (float)Math.hypot(dx, dy), width, .5F),
                PartPose.offsetAndRotation(x1, y1, z, 0, 0, (float)Math.atan2(dy, dx)));
    }
    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        var head = group(root, "head_shell", 0, 9, 0);
        // Stepped circular silhouette with a shallow front and a rounded back.
        float[][] bands = {{-7,1,4.2F,3.6F},{-6,1,5.5F,4.6F},{-5,1.5F,6.5F,5.3F},
                {-3.5F,7,7.1F,5.6F},{3.5F,1.5F,6.5F,5.3F},{5,1,5.5F,4.6F},{6,.7F,4.2F,3.6F}};
        for (int i = 0; i < bands.length; i++) {
            float[] b = bands[i]; float w = b[2], d = b[3];
            box(head, "band_" + i, -w + .65F, b[0], -d, 2 * w - 1.3F, b[1], 2 * d);
            box(head, "edge_l_" + i, -w, b[0], -d + .75F, .65F, b[1], 2 * d - 1.5F);
            box(head, "edge_r_" + i, w - .65F, b[0], -d + .75F, .65F, b[1], 2 * d - 1.5F);
        }
        var face = group(root, "head_white", 0, 9, 0);
        box(face, "forehead", -3.8F, -4.5F, -5.76F, 7.6F, 1, .65F);
        box(face, "upper_cheeks", -5.1F, -3.5F, -5.8F, 10.2F, 1, .7F);
        box(face, "cheeks", -5.8F, -2.5F, -5.82F, 11.6F, 5.7F, .8F);
        box(face, "jaw", -5.1F, 3.2F, -5.8F, 10.2F, 1.3F, .8F);
        box(face, "chin", -4.1F, 4.5F, -5.65F, 8.2F, .8F, 1.1F);
        box(face, "chin_tip", -2.8F, 5.3F, -5.4F, 5.6F, .5F, 1.2F);
        var ink = group(root, "head_black", 0, 9, 0);
        var pupils = group(root, "head_pupils", 0, 9, 0);
        var shine = group(root, "head_shine", 0, 9, 0);
        for (int side : new int[]{-1, 1}) {
            float x = side < 0 ? -2.6F : .02F;
            plate(ink, "eye_edge_" + side, x, -5.8F, -5.95F, 2.58F, 3.65F, .24F, .5F);
            plate(face, "eye_back_" + side, x, -5.8F, -5.91F, 2.58F, 3.65F, 1.5F, .5F);
            plate(face, "eye_" + side, x + .14F, -5.66F, -6.02F, 2.3F, 3.37F, .2F, .43F);
            float px = side < 0 ? -1.25F : .55F;
            plate(pupils, "pupil_" + side, px, -4.6F, -6.16F, .7F, 1.35F, .13F, .17F);
            var glint = group(shine, "glint_" + side, 0, 0, 0);
            box(glint, "pixel", px + .15F, -4.45F, -6.2F, .22F, .3F, .09F);
            for (int i = 0; i < 3; i++)
                line(ink, "whisker_" + side + "_" + i, side * 2.15F, -.95F + i * 1.5F,
                        side * 5.05F, -1.45F + i * 2, -5.98F, .17F);
        }
        line(ink, "nose_line", 0, -1.25F, 0, 3.9F, -6.04F, .18F);
        float[][] smile = {{-4.2F,1.55F},{-3.8F,2.55F},{-2.9F,3.35F},{-1.6F,3.8F},{0,3.95F},
                {1.6F,3.8F},{2.9F,3.35F},{3.8F,2.55F},{4.2F,1.55F}};
        for (int i = 1; i < smile.length; i++)
            line(ink, "smile_" + i, smile[i-1][0], smile[i-1][1], smile[i][0], smile[i][1], -6.04F, .2F);
        var nose = group(root, "head_red", 0, 9, 0);
        roundedBox(nose, "nose", -.88F, -2.7F, -6.9F, 1.76F, 1.7F, 1.1F, .25F);
        box(shine, "nose_glint", -.4F, -2.35F, -6.94F, .4F, .35F, .08F);

        var body = group(root, "body_shell", 0, 0, 0);
        roundedBox(body, "body", -4.1F, 15.6F, -3.4F, 8.2F, 7.1F, 6.8F, .65F);
        var collar = group(root, "blue", 0, 0, 0);
        roundedBox(collar, "collar", -4.25F, 15.6F, -3.65F, 8.5F, .9F, 7.3F, .18F);
        var white = group(root, "white", 0, 0, 0);
        plate(white, "bib", -3.25F, 16.7F, -3.52F, 6.5F, 5.35F, .35F, .8F);
        // Mini Dora's white pom-pom remains on the back, clear of the legs.
        roundedBox(white, "tail", -1.35F, 19.7F, 3.05F, 2.7F, 2.7F, 2.9F, .55F);
        var lines = group(root, "black", 0, 0, 0);
        line(lines, "pocket_rim", -2.55F, 18.55F, 2.55F, 18.55F, -3.92F, .18F);
        float[][] pocket = {{-2.55F,18.55F},{-2.35F,19.65F},{-1.6F,20.5F},{-.75F,20.85F},
                {.75F,20.85F},{1.6F,20.5F},{2.35F,19.65F},{2.55F,18.55F}};
        for (int i = 1; i < pocket.length; i++)
            line(lines, "pocket_" + i, pocket[i-1][0], pocket[i-1][1], pocket[i][0], pocket[i][1], -3.92F, .16F);
        var bell = group(root, "gold", 0, 0, 0);
        roundedBox(bell, "bell", -.95F, 16.1F, -4.5F, 1.9F, 1.8F, 1.35F, .3F);
        box(bell, "rim", -1, 16.65F, -4.56F, 2, .24F, .4F);
        box(lines, "bell_groove", -.85F, 16.95F, -4.6F, 1.7F, .12F, .08F);
        box(lines, "bell_hole", -.23F, 17.2F, -4.58F, .46F, .35F, .08F);
        box(lines, "bell_slot", -.08F, 17.48F, -4.58F, .16F, .27F, .08F);
        for (int side : new int[]{-1, 1}) {
            var arm = group(root, "arm_shell_" + side, side * 4.55F, 17, 0);
            roundedBox(arm, "sleeve", -1.25F, -.7F, -1.3F, 2.5F, 2.7F, 2.6F, .35F);
            var hand = group(root, "arm_white_" + side, side * 4.55F, 17, 0);
            roundedBox(hand, "mitten", -1.35F, 1.25F, -1.65F, 2.7F, 2.65F, 3, .5F);
            var foot = group(root, "foot_" + side, side * 2.05F, 22.3F, 0);
            roundedBox(foot, "foot", -1.9F, -.15F, -3.2F, 3.8F, 1.85F, 5.7F, .4F);
        }
        var lamp = group(root, "lamp", 0, 9, 0);
        roundedBox(lamp, "light", -.7F, -6.7F, -5.6F, 1.4F, 1.25F, 1, .2F);
        var radar = group(root, "radar", 0, 1, 0);
        box(radar, "mast", -.2F, -2, -.2F, .4F, 2.6F, .4F);
        plate(radar, "dish", -1.7F, -2.5F, -.5F, 3.4F, 1.4F, .7F, .35F);
        var cannon = group(root, "cannon", -4.55F, 17, 0);
        roundedBox(cannon, "barrel", -1.5F, .2F, -4.4F, 3, 2.5F, 4, .3F);
        var bore = group(root, "bore", -4.55F, 17, 0);
        plate(bore, "opening", -1F, .7F, -4.48F, 2, 1.5F, .12F, .2F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    public void pose(int color, boolean shutdown, boolean lamp, float walk, float amount, float age,
                     float yaw, float pitch, String action, float actionAge) {
        this.color = color;
        for (ModelPart part : allParts) part.resetPose();
        for (ModelPart head : headParts) {
            head.xRot = shutdown ? .35F : pitch * (float)Math.PI / 180;
            head.yRot = shutdown ? 0 : yaw * (float)Math.PI / 180;
            if (action.equals("happy") && actionAge < 15) head.zRot = (float)Math.sin(age * .7) * .08F;
        }
        boolean blink = shutdown || ((int)age % 110 >= 106);
        // Scale around the eye centres without shifting the head's rotation pivot.
        eyeRoot.yScale = 1;
        for (int i = 0; i < 2; i++) {
            int side = i * 2 - 1;
            for (ModelPart p : pupils[i]) {
                p.yScale = blink ? .13F : 1;
                p.y = blink ? -3.925F * .87F : 0;
            }
            float motion = shutdown ? 0 : (float)Math.sin(walk * .8) * amount * .65F * side;
            feet[i].xRot = motion;
            float arm = shutdown ? .15F : -motion * .8F;
            if (actionAge < 12 && (action.equals("pickup") || action.equals("cannon"))) arm = -1.15F;
            sleeves[i].xRot = arm;
            hands[i].xRot = arm;
            sleeves[i].zRot = -side * .14F;
            hands[i].zRot = -side * .14F;
            glints[i].visible = !blink;
        }
        this.lamp.visible = lamp && !shutdown;
        this.radar.visible = action.equals("radar") && actionAge < 25 && !shutdown;
        this.radar.yRot = age * .25F;
        this.cannon.visible = action.equals("cannon") && actionAge < 12;
        this.bore.visible = this.cannon.visible;
        this.cannon.xRot = this.bore.xRot = -1.15F;
        this.cannon.zRot = this.bore.zRot = .14F;
    }
    @Override public void setupAnim(MiniDoraEntity entity, float walk, float amount, float age, float yaw, float pitch) {
        pose(entity.color(), entity.shutdown(), entity.lit(), walk, amount, age, yaw, pitch, entity.view().getString("Action"), entity.actionAge());
    }
    public void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var vertex = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        float[] dye = DyeColor.byId(color).getTextureDiffuseColors();
        if (color == DyeColor.RED.getId()) dye = RED;
        else if (color == DyeColor.YELLOW.getId()) dye = YELLOW;
        else if (color == DyeColor.GREEN.getId()) dye = GREEN;
        for (ModelPart part : shells)
            part.render(pose, vertex, light, overlay, dye[0], dye[1], dye[2], 1);
        for (ModelPart part : whites)
            part.render(pose, vertex, light, overlay, .98F, .985F, 1, 1);
        for (ModelPart part : inks)
            part.render(pose, vertex, light, overlay, .075F, .085F, .11F, 1);
        nose.render(pose, vertex, light, overlay, .91F, .075F, .12F, 1);
        collar.render(pose, vertex, light, overlay, .16F, .62F, .9F, 1);
        bell.render(pose, vertex, light, overlay, 1, .8F, .18F, 1);
        this.lamp.render(pose, vertex, LightTexture.FULL_BRIGHT, overlay, 1, .88F, .42F, 1);
        for (ModelPart part : metals) part.render(pose, vertex, light, overlay, .55F, .65F, .72F, 1);
    }
    @Override public void renderToBuffer(PoseStack pose, VertexConsumer vertex, int light, int overlay, float red, float green, float blue, float alpha) {
        root.render(pose, vertex, light, overlay, red, green, blue, alpha);
    }
}
