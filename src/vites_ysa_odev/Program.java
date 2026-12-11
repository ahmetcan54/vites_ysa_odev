package vites_ysa_odev;

import java.util.Scanner;

import org.neuroph.core.data.DataSet;

public class Program {

	// 10 ag denemesinde en iyi sonucu veren ag (AgDenemeleri.java)
	static final int[] KATMANLAR = { 3, 10, 10, 1 };   // girdi - ara katmanlar - cikis
	static final double MOMENTUM = 0.7;
	static final double OGRENME_ORANI = 0.5;
	static final double MIN_HATA = 0.001;
	static final int MAX_EPOCH = 1000;
	static final double EGITIM_ORANI = 0.75;           // %75 egitim, %25 test

	// Tekli testte kabul edilen girdi sinirlari (1. Odevdeki sinirlar)
	static final double YUK_MIN = 0, YUK_MAX = 500;        // kg
	static final double DEVIR_MIN = 600, DEVIR_MAX = 7000; // devir/dakika
	static final double EGIM_MIN = -15, EGIM_MAX = 15;     // derece

	public static void main(String[] args) throws Exception {
		Scanner in = new Scanner(System.in);
		DataSet veriSeti = YapaySinirAgi.veriSetiniOku();
		YapaySinirAgi ysa = new YapaySinirAgi(KATMANLAR, MOMENTUM, OGRENME_ORANI, MIN_HATA, MAX_EPOCH);

		System.out.println("Veri seti yuklendi: " + veriSeti.size() + " satir");
		System.out.println("Ag: " + ysa.topolojiMetni() + " | Momentum: " + MOMENTUM
				+ " | Ogrenme Katsayisi: " + OGRENME_ORANI + " | Min Error: " + MIN_HATA
				+ " | Max Epoch: " + MAX_EPOCH);

		int secenek;
		do {
			System.out.println();
			System.out.println("(1) Agi Egit ve Test Et (Momentumlu)");
			System.out.println("(2) Agi Egit ve Test Et (Momentumsuz)");
			System.out.println("(3) Agi Egit Epoch Goster");
			System.out.println("(4) Agi Egit ve Tekli Test (Momentumlu)");
			System.out.println("(5) K-Fold Test");
			System.out.println("(0) Cikis");
			secenek = (int) sayiOku(in, ">> ", 0, 5);

			switch (secenek) {
			case 1:
			case 2: {
				boolean momentumlu = (secenek == 1);
				DataSet[] bolme = YapaySinirAgi.rastgeleBol(veriSeti, EGITIM_ORANI);
				ysa.egit(bolme[0], bolme[1], momentumlu);
				System.out.println("Egitim Tamamlandi (" + (momentumlu ? "Momentumlu" : "Momentumsuz") + ").");
				System.out.printf("Egitim Hata Degeri (MSE): %.6f%n", ysa.getEgitimMSE());
				System.out.printf("Test Hata Degeri   (MSE): %.6f%n", ysa.getTestMSE());
				System.out.printf("Test setinde karar dogrulugu: %%%.1f%n", ysa.kararDogrulugu(bolme[1]));
				break;
			}
			case 3: {
				DataSet[] bolme = YapaySinirAgi.rastgeleBol(veriSeti, EGITIM_ORANI);
				ysa.epochEpochEgit(bolme[0], bolme[1]);
				break;
			}
			case 4: {
				DataSet[] bolme = YapaySinirAgi.rastgeleBol(veriSeti, EGITIM_ORANI);
				ysa.egit(bolme[0], bolme[1], true);
				System.out.printf("Egitim Tamamlandi. Test Hata Degeri (MSE): %.6f%n%n", ysa.getTestMSE());

				double yuk = sayiOku(in, "Arac Yuku (kg): ", YUK_MIN, YUK_MAX);
				double devir = sayiOku(in, "Motor Devri (d/dk): ", DEVIR_MIN, DEVIR_MAX);
				double egim = sayiOku(in, "Yol Egimi (derece, inis icin negatif): ", EGIM_MIN, EGIM_MAX);
				double sonuc = ysa.tekilTest(yuk, devir, egim);
				System.out.printf("Vites Degisimi: %.3f%n", sonuc);
				System.out.println("Karar: " + YapaySinirAgi.karar(sonuc));
				break;
			}
			case 5: {
				int k = (int) sayiOku(in, "k degeri: ", 2, 20);
				double[] ortalama = ysa.kFold(k, veriSeti);
				System.out.printf("Ortalama Egitim Hata Degeri (MSE): %.6f%n", ortalama[0]);
				System.out.printf("Ortalama Test Hata Degeri   (MSE): %.6f%n", ortalama[1]);
				break;
			}
			}
		} while (secenek != 0);
		in.close();
	}

	/**
	 * Aralik disi veya hatali girisi kabul etmez; hem 2.5 hem 2,5 yazimini kabul eder.
	 * (Turkce Windows'ta in.nextDouble() 2.5'i okuyamadigi icin satir olarak okunuyor.)
	 */
	private static double sayiOku(Scanner in, String mesaj, double min, double max) {
		while (true) {
			System.out.print(mesaj.endsWith(">> ") ? mesaj
					: mesaj.replace(": ", " [" + yaz(min) + " - " + yaz(max) + "]: "));
			String giris = in.nextLine().trim().replace(',', '.');
			try {
				double deger = Double.parseDouble(giris);
				if (deger >= min && deger <= max) return deger;
				System.out.println("  Deger aralik disinda, tekrar girin.");
			} catch (NumberFormatException e) {
				System.out.println("  Gecerli bir sayi girin.");
			}
		}
	}

	private static String yaz(double d) {
		return d == Math.rint(d) ? String.valueOf((long) d) : String.format("%.2f", d);
	}
}