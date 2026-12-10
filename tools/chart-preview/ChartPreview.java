package app.easywake;
import java.awt.*; import java.awt.geom.*; import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO; import java.util.*;
public class ChartPreview {
  static class J implements FullChart.Pen { Graphics2D g; J(Graphics2D g){this.g=g; g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);}
    Color c(int a){return new Color(a,true);}
    public void rect(float x0,float y0,float x1,float y1,int col){g.setColor(c(col)); g.fill(new Rectangle2D.Float(x0,y0,x1-x0,y1-y0));}
    public void line(float x0,float y0,float x1,float y1,float w,int col){g.setColor(c(col)); g.setStroke(new BasicStroke(w)); g.draw(new Line2D.Float(x0,y0,x1,y1));}
    public void poly(float[] xs,float[] ys,int n,float w,int col){g.setColor(c(col)); g.setStroke(new BasicStroke(w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND)); Path2D.Float p=new Path2D.Float(); p.moveTo(xs[0],ys[0]); for(int i=1;i<n;i++)p.lineTo(xs[i],ys[i]); g.draw(p);}
    public void area(float[] xs,float[] ys,int n,float base,int top,int bot){Path2D.Float p=new Path2D.Float(); p.moveTo(xs[0],base); for(int i=0;i<n;i++)p.lineTo(xs[i],ys[i]); p.lineTo(xs[n-1],base); p.closePath(); float mn=1e9f; for(int i=0;i<n;i++) mn=Math.min(mn,ys[i]); g.setPaint(new GradientPaint(0,mn,c(top),0,base,c(bot))); g.fill(p);}
    Font f(float s,boolean b){return new Font("SansSerif",b?Font.BOLD:Font.PLAIN,Math.round(s));}
    public void text(String s,float x,float y,float size,int col,int al,boolean b){g.setFont(f(size,b)); g.setColor(c(col)); float w=g.getFontMetrics().stringWidth(s); g.drawString(s, al==0?x:al==1?x-w/2:x-w, y);}
    public float textWidth(String s,float size,boolean b){g.setFont(f(size,b)); return g.getFontMetrics().stringWidth(s);}
  }
  /** 5 days of 5-minute bars, 4:00-20:00 New York time, U-shaped volume. */
  static MarketData.Series fake(int bar, boolean ext){
    MarketData.Series s=new MarketData.Series(); Random r=new Random(7); s.gmtOffset=-5*3600; s.sesStart=570; s.sesEnd=960;
    java.util.List<double[]> b=new ArrayList<>(); double px=182; long day0=1764000000L/86400*86400;
    int days= bar<=4?5:300; int step= bar==1?5: bar==2?15: bar==3?30: bar==4?60 : 1440;
    for(int dd=0; dd<days; dd++){ long base=(day0+dd*86400L)*1000L;
      if(bar<=4){ for(int m=ext?240:570; m<(ext?1200:960); m+=step){ boolean reg=m>=570&&m<960; double vol=reg? (1+3*Math.pow(Math.abs(m-765)/195.0,3))*400000*(step/5.0) : 30000*(step/5.0)*r.nextDouble();
          double o=px, c=px+r.nextGaussian()*(reg?0.35:0.12)*Math.sqrt(step/5.0)+0.01; double hi=Math.max(o,c)+Math.abs(r.nextGaussian())*0.18, lo=Math.min(o,c)-Math.abs(r.nextGaussian())*0.18; px=c;
          b.add(new double[]{base/1000*1000+(m*60L+5*3600)*1000L,o,hi,lo,c,vol}); } }
      else { double o=px,c=px*(1+r.nextGaussian()*0.015+0.0006); double hi=Math.max(o,c)*(1+Math.abs(r.nextGaussian())*0.007), lo=Math.min(o,c)*(1-Math.abs(r.nextGaussian())*0.007); px=c; b.add(new double[]{base+14*3600*1000L,o,hi,lo,c,5e7*(0.6+r.nextDouble())}); }
    }
    int n=b.size(); s.values=new double[n]; s.open=new double[n]; s.hi=new double[n]; s.lo=new double[n]; s.volume=new double[n]; s.times=new long[n];
    for(int i=0;i<n;i++){double[] q=b.get(i); s.times[i]=(long)q[0]; s.open[i]=q[1]; s.hi[i]=q[2]; s.lo[i]=q[3]; s.values[i]=q[4]; s.volume[i]=q[5];}
    s.last=s.values[n-1]; s.prev=s.values[0]; return s; }
  public static void main(String[] a) throws Exception {
    int W=Integer.parseInt(a[0]),H=Integer.parseInt(a[1]); float d=Float.parseFloat(a[2]); int bar=Integer.parseInt(a[3]); boolean ext=a[4].equals("1");
    int type=Integer.parseInt(a[5]); int ind=Integer.parseInt(a[6]); int cross=Integer.parseInt(a[7]); float zoom=Float.parseFloat(a[8]);
    FullChart.State st=new FullChart.State(); st.s=fake(bar,ext); st.bar=bar; st.ext=ext; st.type=type; st.ind=ind; st.topPad=40*d; st.compute(); st.home(W,d); st.count*=zoom; st.clamp();
    if(cross>=0){ st.cross=st.n()-1-cross; st.crossPrice=st.s.values[st.cross]+0.3; }
    BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB); Graphics2D g=img.createGraphics();
    FullChart.draw(new J(g),st,W,H,d);
    // fake top bar to see the layout
    g.setColor(new Color(0x22,0x28,0x31,220)); g.fillRect(0,0,W,(int)(40*d)); g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,(int)(15*d))); g.drawString("←  AAPL  "+FullChart.price(st.s.last),(int)(10*d),(int)(26*d));
    ImageIO.write(img,"png",new File(a[9]));
  }
}
