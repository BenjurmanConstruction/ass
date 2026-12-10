package app.easywake;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO;
public class PrevRate { public static void main(String[] a) throws Exception {
  int W=2400,H=1080; float d=2.75f;
  FullChart.State st=new FullChart.State(); st.s=ChartPreview.fake(1,true); st.bar=1; st.ext=true; st.type=0; st.ind=63; st.topPad=46*d; st.showRate=true; st.rateSel=4;
  st.rates=new Rating.Result[Rating.TF.length]; int[] sc={62,48,35,18,-41};
  for(int i=0;i<5;i++){ st.rates[i]=new Rating.Result(); st.rates[i].ok=true; st.rates[i].score=sc[i]; }
  st.compute(); st.home(W,d); st.count*=1.5f; st.clamp();
  BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB); Graphics2D g=img.createGraphics();
  FullChart.draw(new ChartPreview.J(g),st,W,H,d); ImageIO.write(img,"png",new File("rate.png")); }}
