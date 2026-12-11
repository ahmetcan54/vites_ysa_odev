package vites_ysa_odev;

import java.awt.BasicStroke;
import java.awt.Color;
import java.io.File;
import java.io.IOException;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

/**
 * Birden fazla agin epoch-hata egrilerini AYNI grafikte cizer.
 * (Hocanin MFANN LineChart sinifi 8 renk tanimladigi icin 10 seri icin bu sinif yazildi.)
 */
public class HataGrafigi {

	private static final Color[] RENKLER = {
			new Color(0x1f77b4), new Color(0xff7f0e), new Color(0x2ca02c), new Color(0xd62728),
			new Color(0x9467bd), new Color(0x8c564b), new Color(0xe377c2), new Color(0x7f7f7f),
			new Color(0xbcbd22), new Color(0x17becf), Color.BLACK, Color.MAGENTA };

	/**
	 * @param baslik     grafik basligi
	 * @param seriAdlari her egrinin adi (lejantta gorunur)
	 * @param hatalar    hatalar[i][e] = i. agin e. epoch'taki MSE'si
	 * @param pngDosyasi grafik bu dosyaya da kaydedilir (null ise kaydedilmez)
	 */
	public static void ciz(String baslik, String[] seriAdlari, double[][] hatalar, String pngDosyasi) {
		XYSeriesCollection veri = new XYSeriesCollection();
		for (int i = 0; i < hatalar.length; i++) {
			XYSeries seri = new XYSeries(seriAdlari[i]);
			for (int e = 0; e < hatalar[i].length; e++) {
				seri.add(e + 1, hatalar[i][e]);
			}
			veri.addSeries(seri);
		}

		JFreeChart grafik = ChartFactory.createXYLineChart(baslik, "Epoch", "MSE", veri,
				PlotOrientation.VERTICAL, true, true, false);
		XYPlot cizim = grafik.getXYPlot();
		XYLineAndShapeRenderer cizici = new XYLineAndShapeRenderer(true, false);
		for (int i = 0; i < hatalar.length; i++) {
			cizici.setSeriesPaint(i, RENKLER[i % RENKLER.length]);
			cizici.setSeriesStroke(i, new BasicStroke(1.6f));
		}
		cizim.setRenderer(cizici);

		// Ilk birkac epoch'taki buyuk hata sicramalari ekseni ezmesin:
		// dikey eksen 5. epoch'tan sonraki en buyuk degere gore ayarlanir.
		double ustSinir = 0;
		for (double[] egri : hatalar)
			for (int e = Math.min(5, egri.length - 1); e < egri.length; e++)
				ustSinir = Math.max(ustSinir, egri[e]);
		if (ustSinir > 0) cizim.getRangeAxis().setRange(0, ustSinir * 1.15);
		cizim.setBackgroundPaint(Color.WHITE);
		cizim.setRangeGridlinePaint(new Color(0xdddddd));
		cizim.setDomainGridlinePaint(new Color(0xdddddd));

		if (pngDosyasi != null) {
			try {
				ChartUtils.saveChartAsPNG(new File(pngDosyasi), grafik, 1100, 650);
				System.out.println("Grafik kaydedildi: " + new File(pngDosyasi).getAbsolutePath());
			} catch (IOException e) {
				System.out.println("Grafik kaydedilemedi: " + e.getMessage());
			}
		}

		if (!java.awt.GraphicsEnvironment.isHeadless()) {
			SwingUtilities.invokeLater(() -> {
				JFrame pencere = new JFrame(baslik);
				pencere.setContentPane(new ChartPanel(grafik));
				pencere.setSize(1100, 650);
				pencere.setLocationRelativeTo(null);
				pencere.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
				pencere.setVisible(true);
			});
		}
	}
}