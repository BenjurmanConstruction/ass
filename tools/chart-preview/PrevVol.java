package app.easywake;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO;
public class PrevVol { public static void main(String[] a) throws Exception {
  int W=1600,H=760; float d=2f;
  MarketData.Series s=ChartPreview.fake(3,false); java.util.Random r=new java.util.Random(4);
  for(int i=0;i<s.volume.length;i++){ if(r.nextInt(9)==0) s.volume[i]*=3; else if(r.nextInt(5)==0) s.volume[i]*=0.4; }
  FullChart.State st=new FullChart.State(); st.s=s; st.bar=1; st.compute();
  st.topPad=46*d; st.ind=FullChart.VOL|FullChart.VWAP|FullChart.VOLREAD;
  VolRead.Out o=VolRead.read(s,true); st.volEv=o.events; st.home(W,d); st.clamp();
  BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB); Graphics2D g=img.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
  FullChart.draw(new ChartPreview.J(g),st,W,H,d); ImageIO.write(img,"png",new File("/tmp/rs/vol.png"));
  System.out.println(o.ok+" "+o.why+" events "+o.events.size()+" lean "+o.lean+" "+o.up+o.down+o.notes); }}
