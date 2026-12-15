package app.easywake;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO;
public class PrevHeat { public static void main(String[] a) throws Exception {
  int W=1080,H=2000; float d=2.75f; java.util.Random rnd=new java.util.Random(3);
  int n=Sp500.ALL.length; double[] wt=new double[n], secW=new double[11]; double[] ch=new double[n];
  double[] secBias=new double[11]; for(int s=0;s<11;s++) secBias[s]=rnd.nextGaussian()*0.8;
  for(int i=0;i<n;i++){ double cap=Math.exp(rnd.nextGaussian()*1.1+24.5); if(Sp500.ALL[i].equals("NVDA")||Sp500.ALL[i].equals("AAPL")||Sp500.ALL[i].equals("MSFT")) cap=4e12; wt[i]=Math.pow(Math.max(cap,2e9),0.6); secW[Sp500.SECTOR_OF[i]]+=wt[i]; ch[i]=secBias[Sp500.SECTOR_OF[i]]+rnd.nextGaussian()*1.2; }
  BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB); Graphics2D g=img.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  g.setColor(new Color(0x0D1117)); g.fillRect(0,0,W,H);
  float[][] block=Treemap.layout(secW,0,0,W,H); float head=15*d, gap=2*d;
  for(int s=0;s<11;s++){ java.util.List<Integer> who=new java.util.ArrayList<>(); for(int i=0;i<n;i++) if(Sp500.SECTOR_OF[i]==s) who.add(i);
    double[] part=new double[who.size()]; for(int j=0;j<part.length;j++) part[j]=wt[who.get(j)];
    float[] b=block[s]; float[][] r=Treemap.layout(part,b[0]+gap,b[1]+head,b[2]-b[0]-2*gap,b[3]-b[1]-head-gap);
    for(int j=0;j<part.length;j++){ int i=who.get(j); float[] t=r[j]; g.setColor(new Color(Heat.color(ch[i],0))); g.fillRect(Math.round(t[0]+1),Math.round(t[1]+1),Math.round(t[2]-t[0]-2),Math.round(t[3]-t[1]-2));
      float w=t[2]-t[0],h=t[3]-t[1]; String sym=Sp500.ALL[i]; float size=Math.min(13*d,Math.min(h*0.42f,w/(sym.length()*0.68f))); if(size<6.5f*d) continue;
      g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,Math.round(size))); FontMetrics fm=g.getFontMetrics(); boolean two=h>size*2.5f; float cx=(t[0]+t[2])/2, cy=(t[1]+t[3])/2;
      g.drawString(sym,cx-fm.stringWidth(sym)/2f,cy+(two?-size*0.1f:size*0.36f)); if(two){ g.setFont(new Font("SansSerif",Font.PLAIN,Math.round(size*0.72f))); String p=String.format("%+.1f%%",ch[i]); g.drawString(p,cx-g.getFontMetrics().stringWidth(p)/2f,cy+size*0.85f);} }
    g.setColor(new Color(0xE6EDF3)); g.setFont(new Font("SansSerif",Font.PLAIN,Math.round(10.5f*d))); g.drawString(Sp500.SECTOR[s],b[0]+3*d,b[1]+11.5f*d); }
  ImageIO.write(img,"png",new File("/tmp/rs/heat.png")); }}
