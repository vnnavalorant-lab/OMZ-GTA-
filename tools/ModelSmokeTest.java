import com.example.omz.anim.*;
import java.io.*;
public class ModelSmokeTest {
  public static void main(String[] a) throws Exception {
    OmzModel m = OmzModel.load(new FileInputStream(a[0]));
    System.out.println("bones="+m.boneCount+" verts="+m.vertexCount+" tris="+m.indices.length/3);
    for (String n : m.animNames()) System.out.println(" anim "+n+" frames="+m.anim(n).frames+" dur="+m.anim(n).duration);
    float[] pose=new float[m.poseSize()], tmp=new float[m.poseSize()], sm=new float[m.boneCount*12];
    float[] p=new float[m.vertexCount*3], n=new float[m.vertexCount*3];
    String[] names={"Walking","Punch_Combo_1","Idle_3","Running"}; int[] fr={8,27,100,5};
    for (int i=0;i<4;i++){
      OmzModel.Anim an=m.anim(names[i]);
      m.samplePose(an, fr[i]/an.fps+1e-4f, true, pose); m.skin(pose,sm,p,n);
      double sx=0,sy=0,sz=0; float miny=1e9f,maxy=-1e9f; for(int v=0;v<m.vertexCount;v++){sx+=p[v*3];sy+=p[v*3+1];sz+=p[v*3+2];miny=Math.min(miny,p[v*3+1]);maxy=Math.max(maxy,p[v*3+1]);}
      System.out.printf("%s f%d sum=(%.3f,%.3f,%.3f) y=[%.3f,%.3f] n0=(%.3f,%.3f,%.3f)%n",names[i],fr[i],sx,sy,sz,miny,maxy,n[0],n[1],n[2]);
    }
    // animator smoke test
    OmzAnimator an=new OmzAnimator();
    an.setLoop("Idle_3",1f); for(int i=0;i<10;i++) an.tick();
    an.setLoop("Walking",1f); for(int i=0;i<3;i++) an.tick();
    System.out.printf("blend mid=%.2f prev=%s%n", an.blendWeight(0.5f), an.previous());
    an.buildPose(m,0.5f,pose,tmp);
    an.playOnce("Punch_Combo_1",2.2f); for(int i=0;i<10;i++) an.tick();
    an.setLoop("Walking",1f); System.out.println("oneShot ignores locomotion: cur="+an.current()+" playing="+an.isOneShotPlaying());
    for(int i=0;i<50;i++) an.tick(); an.setLoop("Walking",1f); System.out.println("after: cur="+an.current());
    long t0=System.nanoTime(); for(int i=0;i<200;i++) m.skin(pose,sm,p,n); System.out.printf("skin time: %.2f ms/frame%n",(System.nanoTime()-t0)/200e6);
  }
}
