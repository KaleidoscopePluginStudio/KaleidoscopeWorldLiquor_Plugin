package ict.minesunshineone.worldliquor.recipe;

import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.world.BlockPos;

/** Pixel bounds and seeded input layout ported from the source block/renderer. */
public final class FreezerLayout {
    private FreezerLayout() { }
    public record Input(float x,float y,float z,float frameYaw,float itemYaw,float scale) { }
    public static double[] bounds(Direction facing) {
        return switch(facing) { case EAST->new double[]{2,0,0,15,12,16}; case SOUTH->new double[]{0,0,2,16,12,15}; case WEST->new double[]{1,0,0,14,12,16}; default->new double[]{0,0,1,16,12,14}; };
    }
    public static Input input(BlockPos pos,int slot,boolean block,boolean fluid,Direction facing) {
        if (slot<0 || slot>=4) throw new IllegalArgumentException("Invalid freezer display slot");
        int seed=(pos.y()+pos.z()*31)*31+pos.x();
        var random=new java.util.Random((long)seed+slot*999L);
        float yaw=(float)Math.toRadians(switch(facing) { case NORTH->0; case EAST->270; case SOUTH->180; case WEST->90; default->0; });
        float x=.15625f+(slot%2)*.34375f+.075f+random.nextFloat()*(.34375f-.15f);
        float z=.1875f+(slot/2)*.28125f+.075f+random.nextFloat()*(.28125f-.15f);
        return new Input(x-.5f,(fluid?block?.55f:.65f:.28f)-.5f,z-.5f,yaw,random.nextFloat()*(float)(Math.PI*2),block?.4f:.25f);
    }
    public static float fluidHeight(int amount) { return .25f+.375f*amount/1000f; }
    public static float outputHeight(int count,int maximum) { return .3125f+.3125f*(maximum>0?(float)count/maximum:1); }
}
