package app.easywake;

/**
 * The companies in the S&P 500, by sector, for the heat map and for Market Theory's breadth.
 * Generated from the public list at github.com/datasets/s-and-p-500-companies (fetched
 * Dec 15 2026). The index changes a few names a year: regenerate now and then with
 * the steps in tools/sp500/README.md. Tickers are in Yahoo's spelling (BRK-B, not BRK.B).
 */
final class Sp500 {
    static final String[] SECTOR = {"Tech", "Communications", "Consumer spending", "Banks and finance", "Health care", "Industrials", "Staples", "Energy", "Utilities", "Materials", "Real estate"};
    /** One string of space-separated tickers per sector, in the order of SECTOR. */
    private static final String[] LIST = {
            "ACN ADBE AMD AKAM APH ADI AAPL AMAT ANET ADSK AVGO CDNS CDW CIEN CSCO CTSH "
            + "COHR GLW CRWD DDOG DELL P FFIV FICO FSLR FLEX FTNT IT GEN GDDY HPE HPQ IBM "
            + "INTC INTU JBL KEYS KLAC LRCX LITE MRVL MCHP MU MSFT MPWR MSI NTAP NVDA NXPI "
            + "OKTA ON ORCL PLTR PANW PTC Q QCOM ROP CRM SNDK STX NOW SWKS SMCI SNPS TEL TDY "
            + "TER TXN TRMB TWLO TYL VRSN WDC WDAY ZBRA",
            "GOOGL GOOG APP T CHTR CMCSA ECHO FOXA FOX LYV META NFLX NWSA NWS OMC RDDT "
            + "SKYD TMUS TTWO TKO VZ DIS",
            "ABNB AMZN APTV AZO BBY BKNG CCL CVNA CMG DRI DECK DPZ DASH DHI EBAY EXPE F "
            + "GRMN GM GPC HAS HLT HD LVS LEN LOW LULU MAR MCD MGM NKE NCLH NVR ORLY PHM RL "
            + "ROST RCL SN SBUX TPR TSLA TJX TSCO ULTA WSM WYNN YUM",
            "AFL ALL AXP AIG AMP AON APO ACGL ARES AJG AIZ BAC BRK-B BLK BX XYZ BNY BRO "
            + "COF CBOE SCHW CB CINF C CFG CME COIN CPAY ERIE EG FDS FIS FITB FISV BEN GPN "
            + "GL GS HIG HBAN IBKR ICE IVZ JKHY JPM KEY KKR L MTB MRSH MA MET MCO MS MSCI "
            + "NDAQ NTRS PYPL PNC PFG PGR PRU RJF RF HOOD RKT SPGI STT SYF TROW TRV TFC USB "
            + "V WRB WFC WTW",
            "ABT ABBV A ALGN AMGN BAX BDX BIIB BSX BMY CAH COR CNC CRL CI COO CVS DHR DVA "
            + "DXCM EW ELV GEHC GILD HCA HSIC HUM IDXX ILMN INCY PODD ISRG IQV JNJ LH LLY "
            + "MCK MDT MRK MTD MRNA PFE DGX REGN RMD RVTY SOLV STE SYK TMO UNH UHS VEEV VRTX "
            + "VTRS WAT WST ZBH ZTS",
            "MMM AOS ALLE AME ADP AXON BE BA BR CHRW CARR CAT CTAS FIX CPRT CSX CMI DE DAL "
            + "DOV DD ETN EME EMR EFX EXPD FAST FDX FDXF FERG FTV GE GEV GNRC GD HONA HON "
            + "HWM HUBB HII IEX ITW IR JBHT J JCI LHX LDOS LII LMT MAS NDSN NSC NOC ODFL "
            + "OTIS PCAR PH PAYX PNR PWR RSG ROK ROL RTX SNA LUV SWK TXT TT TDG UBER UNP UAL "
            + "UPS URI VLTO VRSK VRT GWW WAB WM XYL",
            "MO ADM BF-B BG CASY CHD CLX KO CL STZ COST DG DLTR EL GIS HSY HRL KDP KMB KHC "
            + "KR MKC MDLZ MNST PEP PM PG SJM SYY TGT TSN VYLR WMT",
            "APA BKR CVX COP DVN FANG EOG EQT EXE XOM HAL KMI MPC OXY OKE PSX SLB TRGP TPL "
            + "VLO WMB",
            "LNT AEE AEP AWK ATO CNP CMS ED CEG D DTE DUK EIX ETR EVRG ES EXC FE NEE NI "
            + "NRG PCG PNW PPL PEG SRE SO VST WEC XEL",
            "APD ALB AMCR AVY BALL CF CRH DOW ECL FCX IFF IP LIN LYB MLM MOS NEM NUE PKG "
            + "PPG SHW SW STLD VMC",
            "ARE AMT BXP CPT CBRE CSGP CCI DLR EQIX ESS EXR FRT DOC HST INVH IRM KIM MAA "
            + "PLD PSA O REG SBAC SPG UDR VTR VICI VMRK WELL WY"
    };
    static final String[] ALL;
    /** Which sector each of ALL is in. */
    static final int[] SECTOR_OF;

    static {
        int n = 0;
        String[][] parts = new String[LIST.length][];
        for (int i = 0; i < LIST.length; i++) {
            parts[i] = LIST[i].split(" ");
            n += parts[i].length;
        }
        ALL = new String[n];
        SECTOR_OF = new int[n];
        int k = 0;
        for (int i = 0; i < parts.length; i++) {
            for (String s : parts[i]) {
                ALL[k] = s;
                SECTOR_OF[k++] = i;
            }
        }
    }

    private Sp500() {
    }
}
