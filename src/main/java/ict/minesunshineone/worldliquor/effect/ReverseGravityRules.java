package ict.minesunshineone.worldliquor.effect;

final class ReverseGravityRules {
    private ReverseGravityRules(){ }
    static double boost(boolean flying,boolean water,boolean lava,boolean levitation,boolean slowFalling){return flying||water||lava||levitation?0:slowFalling?.09:.16;}
    static double levitation(int amplifier){if(amplifier<0)throw new IllegalArgumentException("Missing levitation");return -.05*((double)amplifier+1);}
    static double eyeOffset(float height,float eyeHeight){return height-2d*eyeHeight;}
    record Chunks(int minX,int minZ,int maxX,int maxZ) { }
    static Chunks collisionChunks(double minX,double minZ,double maxX,double maxZ) {
        if(!Double.isFinite(minX)||!Double.isFinite(minZ)||!Double.isFinite(maxX)||!Double.isFinite(maxZ)||minX>maxX||minZ>maxZ)return null;
        // Collision block neighbors and entity-section queries extend beyond the shifted player box.
        var chunks=new Chunks((int)Math.floor(minX-3)>>4,(int)Math.floor(minZ-3)>>4,(int)Math.floor(maxX+3)>>4,(int)Math.floor(maxZ+3)>>4);
        return (long)chunks.maxX-chunks.minX>8||(long)chunks.maxZ-chunks.minZ>8?null:chunks;
    }
}
