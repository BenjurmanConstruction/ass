package app.easywake;
public class TChart { public static void main(String[] a){
  MarketData.Series s=ChartPreview.fake(1,true); FullChart.State st=new FullChart.State(); st.s=s; st.bar=1; st.compute();
  int reg=0; for(boolean b: st.inSession) if(b) reg++;
  System.out.printf("bars %d, regular-hours bars %d (expect 78/day x 5 = 390)%n", s.values.length, reg);
  // VWAP resets at each new day: first bar of each day equals that bar's typical price
  int resets=0; for(int i=1;i<s.values.length;i++) if(FullChart.day(s,s.times[i])!=FullChart.day(s,s.times[i-1])){ double typ=(s.hi[i]+s.lo[i]+s.values[i])/3; if(Math.abs(st.vwap[i]-typ)<1e-9) resets++; }
  System.out.println("VWAP restarts each day: "+resets+" of 4 day changes");
  System.out.printf("MA200 first value at bar %d (expect 199)%n", firstNum(st.ma200));
  System.out.println("nice steps: "+FullChart.niceStep(0.37)+" "+FullChart.niceStep(3.1)+" "+FullChart.niceStep(17)+" "+FullChart.niceStep(0.0042));
  System.out.printf("yesterday's close %.2f vs last %.2f%n", st.dayPrev, s.values[s.values.length-1]);
  st.home(2400,2.75f); float land=st.count; st.home(1080,2.75f); System.out.printf("landscape shows %.0f bars, portrait %.0f%n", land, st.count);
}
static int firstNum(double[] a){ for(int i=0;i<a.length;i++) if(!Double.isNaN(a[i])) return i; return -1; } }
