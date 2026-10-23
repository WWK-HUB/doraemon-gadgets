package dev.xiaoye.doraemon.client.portal;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Fluid tessellation is section-relative; translate it into the chunk mesh's coordinate system. */
final class TranslatingVertexConsumer implements VertexConsumer {
    private final VertexConsumer target;
    private final double x,y,z;
    TranslatingVertexConsumer(VertexConsumer target,double x,double y,double z) {this.target=target;this.x=x;this.y=y;this.z=z;}
    @Override public VertexConsumer vertex(double a,double b,double c) {target.vertex(a+x,b+y,c+z);return this;}
    @Override public VertexConsumer color(int r,int g,int b,int a) {target.color(r,g,b,a);return this;}
    @Override public VertexConsumer uv(float u,float v) {target.uv(u,v);return this;}
    @Override public VertexConsumer overlayCoords(int u,int v) {target.overlayCoords(u,v);return this;}
    @Override public VertexConsumer uv2(int u,int v) {target.uv2(u,v);return this;}
    @Override public VertexConsumer normal(float a,float b,float c) {target.normal(a,b,c);return this;}
    @Override public void endVertex() {target.endVertex();}
    @Override public void defaultColor(int r,int g,int b,int a) {target.defaultColor(r,g,b,a);}
    @Override public void unsetDefaultColor() {target.unsetDefaultColor();}
}
