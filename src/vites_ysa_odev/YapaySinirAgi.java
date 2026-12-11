package vites_ysa_odev;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

import org.neuroph.core.NeuralNetwork;
import org.neuroph.core.data.DataSet;
import org.neuroph.core.data.DataSetRow;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.nnet.learning.BackPropagation;
import org.neuroph.nnet.learning.MomentumBackpropagation;
import org.neuroph.util.TransferFunctionType;

/**
 * Otomatik vites bulanik modelinden (1. Odev) uretilen veri setini ogrenen
 * cok katmanli algilayici (MLP).
 *
 * Girdiler: arac yuku (kg), motor devri (d/dk), yol egimi (derece)
 * Cikis   : vites degisimi (-1 = kucult, 0 = koru, +1 = buyut)
 */
public class YapaySinirAgi {

	// Dosyalar proje klasorunde (derste gosterildigi gibi)
	private static final File veriDosyasi = new File("veri_seti.txt");
	public static final String MODEL_DOSYASI = "model.nnet";

	private static final int GIRDI_SAYISI = 3;
	private static final int CIKIS_SAYISI = 1;

	// Min-max normalizasyonu icin her sutunun en buyuk / en kucuk degeri
	// (0: yuk, 1: devir, 2: egim, 3: vites degisimi) - veri setinden hesaplanir
	private static double[] maksimumlar;
	private static double[] minimumlar;

	// 1. Odevdeki karar esikleri
	private static final double KUCULT_ESIGI = -0.35;
	private static final double BUYUT_ESIGI = 0.35;

	private final int[] katmanlar;      // ornek: {3, 10, 10, 1}
	private final double momentum;
	private final double ogrenmeOrani;
	private final double minHata;
	private final int epochSayisi;

	private NeuralNetwork<BackPropagation> ag;
	private double egitimMSE;
	private double testMSE;
	private double[] egitimHatalari;    // her epoch sonundaki egitim MSE'si
	private double[] testHatalari;      // her epoch sonundaki test MSE'si

	public YapaySinirAgi(int[] katmanlar, double momentum, double ogrenmeOrani,
			double minHata, int epochSayisi) {
		this.katmanlar = katmanlar;
		this.momentum = momentum;
		this.ogrenmeOrani = ogrenmeOrani;
		this.minHata = minHata;
		this.epochSayisi = epochSayisi;
	}

	// ------------------------------------------------------------------
	// Veri seti
	// ------------------------------------------------------------------

	/**
	 * veri_seti.txt dosyasini okur. Once her sutunun min/max degeri bulunur,
	 * sonra butun degerler min-max ile 0-1 araligina normalize edilir.
	 */
	public static DataSet veriSetiniOku() throws IOException {
		maksimumlar = new double[GIRDI_SAYISI + CIKIS_SAYISI];
		minimumlar = new double[GIRDI_SAYISI + CIKIS_SAYISI];
		for (int i = 0; i < maksimumlar.length; i++) {
			maksimumlar[i] = -Double.MAX_VALUE;
			minimumlar[i] = Double.MAX_VALUE;
		}

		// 1. gecis: min ve max degerleri bul
		for (double[] satir : satirlariOku()) {
			for (int i = 0; i < satir.length; i++) {
				if (satir[i] > maksimumlar[i]) maksimumlar[i] = satir[i];
				if (satir[i] < minimumlar[i]) minimumlar[i] = satir[i];
			}
		}

		// 2. gecis: normalize edip DataSet'e ekle
		DataSet veriSeti = new DataSet(GIRDI_SAYISI, CIKIS_SAYISI);
		for (double[] satir : satirlariOku()) {
			double[] girdi = new double[GIRDI_SAYISI];
			for (int i = 0; i < GIRDI_SAYISI; i++) {
				girdi[i] = min_max(satir[i], minimumlar[i], maksimumlar[i]);
			}
			double[] cikis = { min_max(satir[3], minimumlar[3], maksimumlar[3]) };
			veriSeti.add(new DataSetRow(girdi, cikis));
		}
		return veriSeti;
	}

	/** Dosyadaki satirlari okur. Ondalik ayirac nokta oldugu icin Scanner yerine
	 *  split + parseDouble kullanildi (Turkce Windows'ta Scanner noktayi okuyamaz). */
	private static java.util.List<double[]> satirlariOku() throws IOException {
		java.util.List<double[]> satirlar = new java.util.ArrayList<>();
		try (BufferedReader okuyucu = new BufferedReader(new FileReader(veriDosyasi))) {
			String satir;
			while ((satir = okuyucu.readLine()) != null) {
				if (satir.isBlank()) continue;
				String[] p = satir.trim().split(",");
				satirlar.add(new double[] { Double.parseDouble(p[0]), Double.parseDouble(p[1]),
						Double.parseDouble(p[2]), Double.parseDouble(p[3]) });
			}
		}
		return satirlar;
	}

	/**
	 * Veri setini RASTGELE karistirip egitim ve test olarak boler.
	 * Not: Neuroph'un createTrainingAndTestSubsets metodu satirlari kendisi karistirmiyor,
	 * bu yuzden once shuffle() cagriliyor.
	 */
	public static DataSet[] rastgeleBol(DataSet veriSeti, double egitimOrani) {
		DataSet kopya = new DataSet(GIRDI_SAYISI, CIKIS_SAYISI);
		for (DataSetRow satir : veriSeti) kopya.add(satir);
		kopya.shuffle();
		return kopya.createTrainingAndTestSubsets(egitimOrani, 1 - egitimOrani);
	}

	// ------------------------------------------------------------------
	// Egitim
	// ------------------------------------------------------------------

	private BackPropagation ogrenmeKuraliOlustur(boolean momentumlu) {
		BackPropagation bp;
		if (momentumlu) {
			MomentumBackpropagation mbp = new MomentumBackpropagation();
			mbp.setMomentum(momentum);
			bp = mbp;
		} else {
			bp = new BackPropagation();
		}
		bp.setLearningRate(ogrenmeOrani);
		bp.setMaxError(minHata);
		return bp;
	}

	/**
	 * Menu 1, 2, 4 ve K-Fold: agi momentumlu veya momentumsuz egitir (derste gosterildigi gibi
	 * tek learn() cagrisi; max epoch veya min hataya ulasinca durur), model.nnet'e kaydeder,
	 * egitim ve test MSE'sini hesaplar.
	 */
	public void egit(DataSet egitim, DataSet test, boolean momentumlu) {
		ag = new MultiLayerPerceptron(TransferFunctionType.SIGMOID, katmanlar);
		BackPropagation bp = ogrenmeKuraliOlustur(momentumlu);
		bp.setMaxIterations(epochSayisi);
		ag.setLearningRule(bp);

		ag.learn(egitim);
		ag.save(MODEL_DOSYASI);

		egitimMSE = mse(ag, egitim);
		testMSE = mse(ag, test);
	}

	/**
	 * Menu 3: BP ile egitimi epoch epoch MANUEL calistirir.
	 * Her epoch'tan sonra egitim ve test hatasi aninda ekrana yazilir.
	 */
	public void epochEpochEgit(DataSet egitim, DataSet test) {
		ag = new MultiLayerPerceptron(TransferFunctionType.SIGMOID, katmanlar);
		BackPropagation bp = new BackPropagation();
		bp.setLearningRate(ogrenmeOrani);
		bp.setMaxIterations(epochSayisi); // BURADA ITERASYON EPOCH ILE AYNI
		ag.setLearningRule(bp);

		for (int epoch = 0; epoch < epochSayisi; epoch++) {
			ag.getLearningRule().doOneLearningIteration(egitim); // BURADA ITERASYON BIR EPOCH
			double egitimHata = mse(ag, egitim);
			double testHata = mse(ag, test);
			System.out.printf("Epoch %4d | Egitim MSE: %.6f | Test MSE: %.6f%n",
					epoch + 1, egitimHata, testHata);
		}
		ag.save(MODEL_DOSYASI);
		egitimMSE = mse(ag, egitim);
		testMSE = mse(ag, test);
	}

	/**
	 * 10 ag denemesi icin: momentumlu egitimi epoch epoch yapar ve her epoch'taki
	 * egitim/test MSE'sini kaydeder (grafik icin).
	 * Not: MomentumBackpropagation'da doOneLearningIteration hata verdigi icin
	 * her epoch learn() ile calistiriliyor (setMaxIterations(1) -> 1 learn() = 1 epoch).
	 */
	public void egitVeHatalariKaydet(DataSet egitim, DataSet test) {
		ag = new MultiLayerPerceptron(TransferFunctionType.SIGMOID, katmanlar);
		BackPropagation bp = ogrenmeKuraliOlustur(true);
		bp.setMaxIterations(1);
		ag.setLearningRule(bp);

		egitimHatalari = new double[epochSayisi];
		testHatalari = new double[epochSayisi];
		for (int epoch = 0; epoch < epochSayisi; epoch++) {
			ag.learn(egitim);
			egitimHatalari[epoch] = mse(ag, egitim);
			testHatalari[epoch] = mse(ag, test);
		}
		egitimMSE = egitimHatalari[epochSayisi - 1];
		testMSE = testHatalari[epochSayisi - 1];
	}

	/**
	 * Menu 5: K-Fold cross validation. Veri seti karistirilip k parcaya bolunur;
	 * her parca bir kez test, kalanlari egitim olarak kullanilir.
	 * Donus: {ortalama egitim MSE, ortalama test MSE}
	 */
	public double[] kFold(int k, DataSet veriSeti) {
		DataSet karisik = new DataSet(GIRDI_SAYISI, CIKIS_SAYISI);
		for (DataSetRow satir : veriSeti) karisik.add(satir);
		karisik.shuffle();

		int n = karisik.size();
		double toplamEgitim = 0, toplamTest = 0;

		for (int f = 0; f < k; f++) {
			int baslangic = f * n / k;
			int bitis = (f + 1) * n / k;
			DataSet egitim = new DataSet(GIRDI_SAYISI, CIKIS_SAYISI);
			DataSet test = new DataSet(GIRDI_SAYISI, CIKIS_SAYISI);
			for (int i = 0; i < n; i++) {
				if (i >= baslangic && i < bitis) test.add(karisik.getRowAt(i));
				else egitim.add(karisik.getRowAt(i));
			}
			egit(egitim, test, true);
			System.out.printf("Fold %2d/%d | Egitim MSE: %.6f | Test MSE: %.6f%n",
					f + 1, k, egitimMSE, testMSE);
			toplamEgitim += egitimMSE;
			toplamTest += testMSE;
		}
		return new double[] { toplamEgitim / k, toplamTest / k };
	}

	// ------------------------------------------------------------------
	// Test
	// ------------------------------------------------------------------

	/**
	 * Tekli test: model.nnet'i yukler, gercek (normalize edilmemis) girdilerle
	 * vites degisimi tahminini dondurur (-1..+1 civari).
	 */
	public double tekilTest(double aracYuku, double motorDevri, double yolEgimi) {
		double[] girdiler = { aracYuku, motorDevri, yolEgimi };
		for (int i = 0; i < GIRDI_SAYISI; i++) {
			girdiler[i] = min_max(girdiler[i], minimumlar[i], maksimumlar[i]);
		}
		NeuralNetwork<?> sinirselAg = NeuralNetwork.createFromFile(MODEL_DOSYASI);
		sinirselAg.setInput(girdiler);
		sinirselAg.calculate();
		return ters_min_max(sinirselAg.getOutput()[0], minimumlar[3], maksimumlar[3]);
	}

	/**
	 * Agin verdigi karar (kucult/koru/buyut) ile bulanik modelin karari
	 * kac satirda ayni? Donus: yuzde (0-100).
	 */
	public double kararDogrulugu(DataSet veriSeti) {
		int dogru = 0;
		for (DataSetRow satir : veriSeti) {
			ag.setInput(satir.getInput());
			ag.calculate();
			double tahmin = ters_min_max(ag.getOutput()[0], minimumlar[3], maksimumlar[3]);
			double gercek = ters_min_max(satir.getDesiredOutput()[0], minimumlar[3], maksimumlar[3]);
			if (karar(tahmin).equals(karar(gercek))) dogru++;
		}
		return 100.0 * dogru / veriSeti.size();
	}

	public static String karar(double vitesDegisimi) {
		if (vitesDegisimi <= KUCULT_ESIGI) return "VITES KUCULT (azalt)";
		if (vitesDegisimi >= BUYUT_ESIGI) return "VITES BUYUT (arttir)";
		return "VITESI KORU (sabit)";
	}

	// ------------------------------------------------------------------
	// Yardimci metotlar
	// ------------------------------------------------------------------

	/**
	 * Ortalama karesel hata (derste gosterilen test() ile ayni hesap):
	 * her satirin MSE'si bulunur, sonra satir sayisina bolunur.
	 */
	public static double mse(NeuralNetwork<?> sinirselAg, DataSet veriSeti) {
		double toplamHata = 0;
		for (DataSetRow satir : veriSeti) {
			sinirselAg.setInput(satir.getInput());
			sinirselAg.calculate();
			toplamHata += MSE(satir.getDesiredOutput(), sinirselAg.getOutput());
		}
		return toplamHata / veriSeti.size();
	}

	public static double MSE(double[] beklenen, double[] cikti) {
		double toplam = 0;
		for (int i = 0; i < beklenen.length; i++)
			toplam += Math.pow(beklenen[i] - cikti[i], 2);
		return toplam / beklenen.length;
	}

	public static double min_max(double x, double xmin, double xmax) {
		return (x - xmin) / (xmax - xmin);
	}

	public static double ters_min_max(double x, double xmin, double xmax) {
		return xmin + x * (xmax - xmin);
	}

	public static double getMinimum(int sutun) { return minimumlar[sutun]; }
	public static double getMaksimum(int sutun) { return maksimumlar[sutun]; }

	public double getEgitimMSE() { return egitimMSE; }
	public double getTestMSE() { return testMSE; }
	public double[] getEgitimHatalari() { return egitimHatalari; }
	public double[] getTestHatalari() { return testHatalari; }

	public String topolojiMetni() {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < katmanlar.length; i++) {
			if (i > 0) sb.append("-");
			sb.append(katmanlar[i]);
		}
		return sb.toString();
	}
}