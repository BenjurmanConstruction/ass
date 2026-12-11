package app.easywake;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO;
public class PrevHist { public static void main(String[] a) throws Exception {
  int W=1600,H=760; float d=2f;
  MarketData.Series s=ChartPreview.fake(3,true); FullChart.State st=new FullChart.State(); st.s=s; st.bar=1; st.compute();
  st.topPad=46*d; st.ind=FullChart.VOL|FullChart.VWAP|FullChart.MA9|FullChart.MA20; st.showRateLine=true;
  st.rateHist=Rating.historyOn(s,true,320); st.home(W,d); st.clamp();
  BufferedImage img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB); Graphics2D g=img.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
  FullChart.draw(new ChartPreview.J(g),st,W,H,d); ImageIO.write(img,"png",new File("/tmp/rs/hist.png"));
  Rating.Track[] t=Rating.backtest(Rating.regularOnly(s),true,5); System.out.println(Rating.trackText(t,5)); }}
