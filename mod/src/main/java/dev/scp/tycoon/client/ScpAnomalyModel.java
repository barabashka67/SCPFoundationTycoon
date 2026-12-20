package dev.scp.tycoon.client;

import dev.scp.tycoon.entity.ScpAnomalyEntity;
import net.minecraft.client.model.*;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Procedural per-anomaly geometry and simple locomotion/ability animation. */
public final class ScpAnomalyModel extends EntityModel<ScpAnomalyEntity> {
    private final ModelPart root, body, head, leftArm, rightArm, leftLeg, rightLeg, tail, jaw;
    private final String id;
    public ScpAnomalyModel(ModelPart root, String id) {
        this.root=root; this.id=id;
        body=root.getChild("body"); head=root.getChild("head");
        leftArm=root.getChild("left_arm"); rightArm=root.getChild("right_arm");
        leftLeg=root.getChild("left_leg"); rightLeg=root.getChild("right_leg");
        tail=root.getChild("tail"); jaw=root.getChild("jaw");
    }
    public static TexturedModelData data(String id) {
        ModelData data=new ModelData(); ModelPartData r=data.getRoot();
        boolean small=id.equals("scp_999")||id.equals("scp_131")||id.equals("scp_1048");
        boolean beast=id.equals("scp_682")||id.equals("scp_939")||id.equals("scp_3199")||id.equals("scp_1507");
        float bodyW=small?7:beast?10:8, bodyH=small?7:beast?7:10, bodyD=beast?12:5;
        r.addChild("body",ModelPartBuilder.create().uv(16,16).cuboid(-bodyW/2,-bodyH/2,-bodyD/2,bodyW,bodyH,bodyD),ModelTransform.pivot(0,small?16:12,0));
        float headW=id.equals("scp_682")?8:small?5:7;
        float headH=id.equals("scp_682")?6:small?5:8;
        r.addChild("head",ModelPartBuilder.create().uv(0,0).cuboid(-headW/2,-headH,-4,headW,headH,7)
            .uv(0,40).cuboid(-headW/2,-headH-1,-2,headW,2,3),ModelTransform.pivot(0,small?10:3,beast?-4:0));
        r.addChild("left_arm",ModelPartBuilder.create().uv(40,16).cuboid(-1,-1,-2,3,small?4:9,4),ModelTransform.pivot(bodyW/2-1,small?15:8,0));
        r.addChild("right_arm",ModelPartBuilder.create().uv(40,16).cuboid(-2,-1,-2,3,small?4:9,4),ModelTransform.pivot(-bodyW/2+1,small?15:8,0));
        r.addChild("left_leg",ModelPartBuilder.create().uv(0,16).cuboid(-2,0,-2,4,small?3:9,4),ModelTransform.pivot(beast?3:-2,small?19:17,0));
        r.addChild("right_leg",ModelPartBuilder.create().uv(0,16).cuboid(-2,0,-2,4,small?3:9,4),ModelTransform.pivot(beast?-3:2,small?19:17,0));
        ModelPartBuilder tailBuilder=ModelPartBuilder.create().uv(32,40).cuboid(-2,-2,0,4,4,id.equals("scp_682")?12:beast?8:2);
        r.addChild("tail",tailBuilder,ModelTransform.pivot(0,beast?13:17,bodyD/2-1));
        r.addChild("jaw",ModelPartBuilder.create().uv(0,48).cuboid(-3,0,-4,6,2,5),ModelTransform.pivot(0,small?13:4,0));
        if(id.equals("scp_682")) {
            r.addChild("crest_l",ModelPartBuilder.create().uv(40,40).cuboid(0,-5,-1,2,6,2),ModelTransform.pivot(3,2,-3));
            r.addChild("crest_r",ModelPartBuilder.create().uv(40,40).cuboid(-2,-5,-1,2,6,2),ModelTransform.pivot(-3,2,-3));
        } else if(id.equals("scp_939")||id.equals("scp_3199")) {
            r.addChild("snout",ModelPartBuilder.create().uv(44,0).cuboid(-2,-2,-7,4,3,5),ModelTransform.pivot(0,3,-1));
        } else if(id.equals("scp_035")) {
            r.addChild("mask",ModelPartBuilder.create().uv(0,0).cuboid(-4,-6,-5,8,8,2),ModelTransform.pivot(0,3,0));
        } else if(id.equals("scp_457")) {
            r.addChild("flame",ModelPartBuilder.create().uv(40,40).cuboid(-2,-8,-1,4,7,2),ModelTransform.pivot(0,1,0));
        } else if(id.equals("scp_106")) {
            r.addChild("cloak",ModelPartBuilder.create().uv(24,32).cuboid(-5,0,-2,10,13,3),ModelTransform.pivot(0,5,2));
        } else if(id.equals("scp_131")) {
            r.addChild("eye",ModelPartBuilder.create().uv(48,16).cuboid(-2,-3,-5,4,4,2),ModelTransform.pivot(0,11,0));
        } else if(id.equals("scp_1048")||id.equals("scp_1048_a")) {
            r.addChild("ear_l",ModelPartBuilder.create().uv(40,40).cuboid(-1,-5,-1,2,6,2),ModelTransform.pivot(3,0,0));
            r.addChild("ear_r",ModelPartBuilder.create().uv(40,40).cuboid(-1,-5,-1,2,6,2),ModelTransform.pivot(-3,0,0));
        }
        return TexturedModelData.of(data,64,64);
    }
    @Override public void setAngles(ScpAnomalyEntity e,float limbAngle,float limbDistance,float age,float headYaw,float headPitch) {
        head.yaw=headYaw*0.017453292F; head.pitch=headPitch*0.017453292F;
        float speed=id.equals("scp_682")||id.equals("scp_939")?1.5F:1F;
        leftLeg.pitch=(float)Math.cos(limbAngle*0.6662F)*1.4F*limbDistance*speed;
        rightLeg.pitch=(float)Math.cos(limbAngle*0.6662F+Math.PI)*1.4F*limbDistance*speed;
        leftArm.pitch=(float)Math.cos(limbAngle*0.6662F+Math.PI)*1.1F*limbDistance;
        rightArm.pitch=(float)Math.cos(limbAngle*0.6662F)*1.1F*limbDistance;
        tail.yaw=(float)Math.sin(age*0.12F)*0.25F;
        tail.pitch=(float)Math.cos(age*0.09F)*0.12F;
        jaw.pitch=id.equals("scp_939")||id.equals("scp_682")?(float)Math.sin(age*0.18F)*0.18F:0;
        if(id.equals("scp_999")) body.pivotY=16+(float)Math.sin(age*0.16F)*0.8F;
        if(id.equals("scp_106")) body.roll=(float)Math.sin(age*0.08F)*0.08F;
    }
    @Override public void render(MatrixStack matrices, VertexConsumer vertices,int light,int overlay,float red,float green,float blue,float alpha) {
        root.render(matrices,vertices,light,overlay,red,green,blue,alpha);
    }
}