package dev.xiaoye.doraemon.client.orchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

public final class OrchestraModel extends EntityModel<OrchestraEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "orchestra"), "main");

    private final ModelPart root;
    private final ModelPart violinist, flutist, drummer;
    private final ModelPart violin, bow, flute, leftMallet, rightMallet;

    public OrchestraModel(ModelPart root) {
        this.root = root;
        violinist = root.getChild("violinist");
        violin = violinist.getChild("violin");
        bow = violinist.getChild("bow");
        flutist = root.getChild("flutist");
        flute = flutist.getChild("flute");
        drummer = root.getChild("drummer");
        leftMallet = drummer.getChild("left_mallet");
        rightMallet = drummer.getChild("right_mallet");
    }

    // Each swatch in the entity texture is 32 pixels wide, enough for every cube's UV net.
    private static void cube(PartDefinition part, String name, int color,
                             float x, float y, float z, float width, float height, float depth) {
        part.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs((color % 8) * 32 + 1, (color / 8) * 32 + 1)
                .addBox(x, y, z, width, height, depth), PartPose.ZERO);
    }

    private static PartDefinition musician(PartDefinition root, String name, float x,
                                            int clothes, int lightClothes, int darkClothes,
                                            int hair, int lightHair, int darkHair) {
        PartDefinition player = root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, 0, 0));

        // Rounded robe, cream face, bob haircut, white gloves and two separate shoes.
        cube(player, "robe_top", clothes, -1.58f, 20.27f, -1.0f, 3.16f, 1.14f, 2.5f);
        cube(player, "robe_belly", clothes, -2.03f, 21.2f, -1.18f, 4.06f, 1.66f, 2.88f);
        cube(player, "robe_hem", darkClothes, -1.73f, 22.72f, -1.1f, 3.46f, .65f, 2.72f);
        cube(player, "robe_light", lightClothes, -1.89f, 21.39f, -1.28f, .91f, 1.28f, .18f);
        cube(player, "robe_front", clothes, -1.58f, 21.53f, -1.3f, 3.16f, 1.22f, .22f);

        cube(player, "hair_back", darkHair, -1.73f, 17.0f, -.95f, 3.46f, 3.25f, 2.65f);
        cube(player, "face", 6, -1.48f, 17.5f, -1.55f, 2.96f, 2.75f, 2.5f);
        cube(player, "face_shadow", 7, -1.34f, 19.75f, -1.60f, 2.68f, .36f, .12f);
        cube(player, "hair_cap", hair, -1.78f, 16.57f, -1.38f, 3.56f, 1.14f, 3.0f);
        cube(player, "hair_crown", lightHair, -1.12f, 16.13f, -1.22f, 2.24f, .57f, 2.7f);
        cube(player, "hair_left", hair, -1.92f, 17.33f, -1.39f, .59f, 2.51f, 3.0f);
        cube(player, "hair_right", hair, 1.33f, 17.33f, -1.39f, .59f, 2.51f, 3.0f);
        cube(player, "hair_left_tip", darkHair, -1.77f, 19.55f, -.95f, .53f, .55f, 2.35f);
        cube(player, "hair_right_tip", darkHair, 1.24f, 19.55f, -.95f, .53f, .55f, 2.35f);
        cube(player, "bang_left", hair, -1.46f, 17.33f, -1.67f, 1.05f, .56f, .34f);
        cube(player, "bang_center", lightHair, -.44f, 17.13f, -1.68f, 1.0f, .73f, .35f);
        cube(player, "bang_right", hair, .52f, 17.32f, -1.67f, .97f, .53f, .34f);
        cube(player, "hair_strand_left", darkHair, -1.17f, 16.52f, -1.51f, .16f, .89f, .17f);
        cube(player, "hair_strand_right", darkHair, .8f, 16.46f, -1.51f, .16f, .9f, .17f);

        // Short horizontal slits read as closed eyes at this size.
        cube(player, "left_eye", 8, -1.02f, 18.93f, -1.70f, .73f, .16f, .15f);
        cube(player, "right_eye", 8, .32f, 18.93f, -1.70f, .73f, .16f, .15f);
        cube(player, "left_lash", 8, -.99f, 18.8f, -1.70f, .15f, .2f, .15f);
        cube(player, "right_lash", 8, .9f, 18.8f, -1.70f, .15f, .2f, .15f);

        cube(player, "left_shoe", 22, -1.73f, 23.32f, -1.52f, 1.36f, .68f, 2.0f);
        cube(player, "right_shoe", 22, .37f, 23.32f, -1.52f, 1.36f, .68f, 2.0f);
        cube(player, "left_shoe_toe", 23, -1.58f, 23.45f, -1.58f, 1.06f, .2f, .16f);
        cube(player, "right_shoe_toe", 23, .52f, 23.45f, -1.58f, 1.06f, .2f, .16f);
        return player;
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition violinist = musician(root, "violinist", -5f, 0, 1, 2, 3, 4, 5);
        cube(violinist, "left_sleeve", 0, -2.13f, 20.45f, -1.66f, .75f, 1.15f, 1.38f);
        cube(violinist, "right_sleeve", 0, 1.38f, 20.45f, -1.66f, .75f, 1.15f, 1.38f);
        cube(violinist, "left_glove", 9, -2.18f, 20.83f, -2.34f, .9f, .77f, .85f);
        cube(violinist, "right_glove", 9, 1.16f, 20.7f, -2.34f, .91f, .78f, .85f);
        PartDefinition violin = violinist.addOrReplaceChild("violin", CubeListBuilder.create(),
                PartPose.offsetAndRotation(.22f, 20.82f, -2.53f, 0, 0, -.09f));
        cube(violin, "lower_body", 26, -.35f, -.21f, -.4f, 1.48f, .67f, .8f);
        cube(violin, "upper_body", 25, -.18f, -.32f, -.48f, 1.25f, .51f, .94f);
        cube(violin, "bridge", 24, .33f, -.39f, -.52f, .25f, .21f, 1.01f);
        cube(violin, "neck", 24, 1.02f, -.2f, -.19f, 1.27f, .27f, .39f);
        cube(violin, "scroll", 26, 2.21f, -.3f, -.23f, .35f, .45f, .47f);
        PartDefinition bow = violinist.addOrReplaceChild("bow", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-.45f, 20.52f, -3.16f, 0, 0, -.48f));
        cube(bow, "wood", 31, -1.43f, -.11f, -.08f, 2.86f, .2f, .16f);
        cube(bow, "bow_hair", 9, -1.19f, .11f, -.09f, 2.38f, .09f, .14f);

        PartDefinition flutist = musician(root, "flutist", 0, 10, 11, 12, 13, 14, 15);
        cube(flutist, "left_sleeve", 10, -2.12f, 20.42f, -1.67f, .72f, 1.12f, 1.34f);
        cube(flutist, "right_sleeve", 10, 1.4f, 20.42f, -1.67f, .72f, 1.12f, 1.34f);
        cube(flutist, "left_glove", 9, -1.76f, 20.57f, -2.4f, .85f, .8f, .88f);
        cube(flutist, "right_glove", 9, .83f, 20.47f, -2.4f, .85f, .8f, .88f);
        PartDefinition flute = flutist.addOrReplaceChild("flute", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0, 20.68f, -2.48f, 0, 0, -.13f));
        cube(flute, "dark_pipe", 12, -2.15f, -.17f, -.2f, 4.3f, .35f, .43f);
        cube(flute, "green_pipe", 11, -2.0f, -.23f, -.26f, 3.9f, .16f, .53f);
        cube(flute, "mouthpiece", 6, -.24f, -.3f, -.33f, .49f, .28f, .66f);
        cube(flute, "key_one", 30, .86f, -.27f, -.29f, .15f, .15f, .6f);
        cube(flute, "key_two", 30, 1.45f, -.27f, -.29f, .15f, .15f, .6f);

        PartDefinition drummer = musician(root, "drummer", 5f, 16, 17, 18, 19, 20, 21);
        cube(drummer, "left_sleeve", 16, -2.11f, 20.38f, -1.69f, .77f, 1.23f, 1.4f);
        cube(drummer, "right_sleeve", 16, 1.34f, 20.38f, -1.69f, .77f, 1.23f, 1.4f);
        cube(drummer, "harness", 22, -.88f, 20.41f, -2.24f, 1.76f, 1.45f, .44f);
        cube(drummer, "drum_shell", 29, -1.53f, 21.42f, -3.23f, 3.06f, 1.69f, 1.55f);
        cube(drummer, "drum_front", 29, -1.42f, 21.55f, -3.39f, 2.84f, 1.46f, .2f);
        cube(drummer, "top_rim", 30, -1.58f, 21.28f, -3.33f, 3.16f, .32f, 1.68f);
        cube(drummer, "lower_rim", 30, -1.55f, 22.92f, -3.35f, 3.1f, .22f, 1.68f);
        cube(drummer, "drum_left_rim", 30, -1.52f, 21.48f, -3.48f, .15f, 1.51f, .3f);
        cube(drummer, "drum_right_rim", 30, 1.37f, 21.48f, -3.48f, .15f, 1.51f, .3f);
        for (int i = 0; i < 3; i++) {
            float x = -1.05f + i * 1.0f;
            PartDefinition laceLeft = drummer.addOrReplaceChild("lace_left_" + i, CubeListBuilder.create(),
                    PartPose.offsetAndRotation(x, 22.38f, -3.51f, 0, 0, -.37f));
            cube(laceLeft, "gold", 30, -.08f, -.48f, 0, .16f, .95f, .08f);
            PartDefinition laceRight = drummer.addOrReplaceChild("lace_right_" + i, CubeListBuilder.create(),
                    PartPose.offsetAndRotation(x + .42f, 22.38f, -3.51f, 0, 0, .37f));
            cube(laceRight, "gold", 30, -.08f, -.48f, 0, .16f, .95f, .08f);
        }
        PartDefinition leftMallet = drummer.addOrReplaceChild("left_mallet", CubeListBuilder.create(),
                PartPose.offset(-1.4f, 20.84f, -2.58f));
        cube(leftMallet, "glove", 9, -.45f, .06f, -.4f, .9f, .75f, .78f);
        cube(leftMallet, "shaft", 31, -.12f, -.64f, -.08f, .24f, .77f, .22f);
        cube(leftMallet, "tip", 29, -.38f, -.89f, -.31f, .76f, .49f, .68f);
        PartDefinition rightMallet = drummer.addOrReplaceChild("right_mallet", CubeListBuilder.create(),
                PartPose.offset(1.4f, 20.84f, -2.58f));
        cube(rightMallet, "glove", 9, -.45f, .06f, -.4f, .9f, .75f, .78f);
        cube(rightMallet, "shaft", 31, -.12f, -.64f, -.08f, .24f, .77f, .22f);
        cube(rightMallet, "tip", 29, -.38f, -.89f, -.31f, .76f, .49f, .68f);

        return LayerDefinition.create(mesh, 256, 128);
    }

    @Override public void setupAnim(OrchestraEntity entity, float limbSwing, float limbSwingAmount,
                                    float age, float yaw, float pitch) {
        float beat = entity.isPerforming() ? (float) Math.sin(age * .58f) : 0;
        float step = entity.isFollowing() ? Math.min(1f, limbSwingAmount * 2f) : 0;
        violinist.y = -(float) Math.abs(Math.sin(limbSwing * .8f)) * .35f * step;
        flutist.y = -(float) Math.abs(Math.sin(limbSwing * .8f + 2f)) * .35f * step;
        drummer.y = -(float) Math.abs(Math.sin(limbSwing * .8f + 4f)) * .35f * step;
        violin.zRot = entity.isPerforming() ? -.09f + beat * .04f : -.09f;
        bow.zRot = entity.isPerforming() ? -.48f + beat * .2f : -.48f;
        flute.zRot = entity.isPerforming() ? -.13f + beat * .05f : -.13f;
        leftMallet.zRot = entity.isPerforming() ? -.2f + beat * .28f : -.2f;
        rightMallet.zRot = entity.isPerforming() ? .2f - beat * .28f : .2f;
    }

    @Override public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay,
                                         float red, float green, float blue, float alpha) {
        root.render(pose, consumer, light, overlay, red, green, blue, alpha);
    }
}
