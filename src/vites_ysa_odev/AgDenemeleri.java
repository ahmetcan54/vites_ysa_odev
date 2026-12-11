package vites_ysa_odev;

import java.io.PrintWriter;
import java.util.Locale;

import org.neuroph.core.data.DataSet;

/**
 * 10 farkli ag topolojisini ayni egitim/test bolmesi uzerinde dener,
 * sonuc tablosunu yazdirir ve 10 agin epoch-hata egrilerini ayni grafikte cizer.
 */
public class AgDenemeleri {

	static final int EPOCH = 1000;
	static final double MIN_HATA = 0.001;

	// {katmanlar}, ogrenme orani, momentum
	static final Object[][] DENEMELER = {
			{ new int[] { 3, 3, 1 },       0.2, 0.7 },
			{ new int[] { 3, 5, 1 },       0.2, 0.7 },
			{ new int[] { 3, 10, 1 },      0.2, 0.7 },
			{ new int[] { 3, 20, 1 },      0.2, 0.7 },
			{ new int[] { 3, 5, 5, 1 },    0.2, 0.7 },
			{ new int[] { 3, 10, 10, 1 },  0.2, 0.7 },
			{ new int[] { 3, 20, 10, 1 },  0.2, 0.7 },
			{ new int[] { 3, 10, 10, 1 },  0.05, 0.7 },
			{ new int[] { 3, 10, 10, 1 },  0.5, 0.7 },
			{ new int[] { 3, 10, 10, 1 },  0.2, 0.9 } };

	public static void main(String[] args) throws Exception {
		DataSet veriSeti = YapaySinirAgi.veriSetiniOku();
		// Adil karsilastirma icin 10 ag da AYNI rastgele bolme ile egitilir
		DataSet[] bolme = YapaySinirAgi.rastgeleBol(veriSeti, 0.75);
		DataSet egitim = bolme[0], test = bolme[1];
		System.out.println("Veri: " + veriSeti.size() + " satir | Egitim: " + egitim.size()
				+ " | Test: " + test.size() + " | Epoch: " + EPOCH + "\n");

		int n = DENEMELER.length;
		double[][] testEgrileri = new double[n][];
		double[][] egitimEgrileri = new double[n][];
		String[] adlar = new String[n];
		int enIyi = 0;
		double enIyiTest = Double.MAX_VALUE;

		System.out.printf("%-3s %-12s %-7s %-9s %-12s %-12s %-6s%n",
				"No", "Topoloji", "OgrOr.", "Momentum", "Egitim MSE", "Test MSE", "Sure");
		try (PrintWriter tablo = new PrintWriter("deneme_sonuclari.csv");
				PrintWriter egriler = new PrintWriter("deneme_test_egrileri.csv")) {
			tablo.println("no;topoloji;ogrenme_orani;momentum;epoch;egitim_mse;test_mse;sure_sn");
			for (int i = 0; i < n; i++) {
				int[] katmanlar = (int[]) DENEMELER[i][0];
				double lr = (double) DENEMELER[i][1];
				double mom = (double) DENEMELER[i][2];

				YapaySinirAgi ysa = new YapaySinirAgi(katmanlar, mom, lr, MIN_HATA, EPOCH);
				long t0 = System.currentTimeMillis();
				ysa.egitVeHatalariKaydet(egitim, test);
				double sure = (System.currentTimeMillis() - t0) / 1000.0;

				testEgrileri[i] = ysa.getTestHatalari();
				egitimEgrileri[i] = ysa.getEgitimHatalari();
				adlar[i] = "Ag " + (i + 1) + " (" + ysa.topolojiMetni() + ", lr=" + lr + ", m=" + mom + ")";

				System.out.printf(Locale.US, "%-3d %-12s %-7.2f %-9.1f %-12.6f %-12.6f %.1f sn%n",
						i + 1, ysa.topolojiMetni(), lr, mom, ysa.getEgitimMSE(), ysa.getTestMSE(), sure);
				tablo.printf(Locale.US, "%d;%s;%.2f;%.1f;%d;%.6f;%.6f;%.1f%n",
						i + 1, ysa.topolojiMetni(), lr, mom, EPOCH, ysa.getEgitimMSE(), ysa.getTestMSE(), sure);

				if (ysa.getTestMSE() < enIyiTest) {
					enIyiTest = ysa.getTestMSE();
					enIyi = i;
				}
			}
			// Epoch basina test hatalari (rapordaki grafik/tablolar icin)
			for (int e = 0; e < EPOCH; e++) {
				StringBuilder sb = new StringBuilder().append(e + 1);
				for (int i = 0; i < n; i++) sb.append(';').append(String.format(Locale.US, "%.6f", testEgrileri[i][e]));
				egriler.println(sb);
			}
		}

		System.out.println("\nEn iyi ag: " + adlar[enIyi] + " | Test MSE = " + String.format("%.6f", enIyiTest));
		HataGrafigi.ciz("10 Farkli Agin Test Hatasi (MSE)", adlar, testEgrileri, "on_ag_test_hatasi.png");
		HataGrafigi.ciz("10 Farkli Agin Egitim Hatasi (MSE)", adlar, egitimEgrileri, "on_ag_egitim_hatasi.png");
	}
}