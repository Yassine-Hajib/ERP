package controller;

import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import model.DashboardData;
import model.DashboardData.*;
import service.DashboardService;
import security.Permission;
import security.SessionManager;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Logger;
import java.util.logging.Level;

public final class DashboardController {
    @FXML private ComboBox<String> period;
    @FXML private ComboBox<Currency> currency;
    @FXML private DatePicker from, to;
    @FXML private Label currencyCaption, status;
    @FXML private VBox results;
    @FXML private Button exportButton;
    private final DashboardService service = new DashboardService();
    private DashboardData snapshot;
    private Filter snapshotFilter;
    private final NumberFormat amounts = NumberFormat.getNumberInstance(Locale.FRANCE);
    private boolean initialized;
    private static final Logger LOG = Logger.getLogger(DashboardController.class.getName());

    @FXML private void initialize() {
        amounts.setMinimumFractionDigits(2);
        amounts.setMaximumFractionDigits(2);
        period.getItems().setAll("Tout l'historique", "30 derniers jours", "Ce mois", "Cette année", "Personnalisée");
        period.getSelectionModel().selectFirst();
        from.setValue(LocalDate.now().minusDays(29));
        to.setValue(LocalDate.now());
        from.setEditable(false); to.setEditable(false);
        boolean sales = SessionManager.hasPermission(Permission.SALES);
        currency.setVisible(sales); currency.setManaged(sales);
        currencyCaption.setVisible(sales); currencyCaption.setManaged(sales);
        initialized = true;
        setPeriod();
    }

    @FXML private void setPeriod() {
        if (!initialized) return;
        LocalDate now = LocalDate.now();
        String p = period.getValue();
        boolean custom = "Personnalisée".equals(p);
        from.setDisable(!custom); to.setDisable(!custom);
        switch (p == null ? "" : p) {
            case "30 derniers jours" -> { from.setValue(now.minusDays(29)); to.setValue(now); }
            case "Ce mois" -> { from.setValue(now.withDayOfMonth(1)); to.setValue(now); }
            case "Cette année" -> { from.setValue(now.withDayOfYear(1)); to.setValue(now); }
            default -> {}
        }
        if (!custom) refresh(); else {
            invalidate("Choisissez les dates et cliquez sur Actualiser.");
        }
    }

    @FXML private void changed() {
        if (initialized) invalidate("Filtres modifiés — cliquez sur Actualiser.");
    }

    private void invalidate(String message) {
        snapshot = null; snapshotFilter = null;
        exportButton.setDisable(true);
        status.setText(message);
        results.getChildren().clear();
    }

    @FXML private void refresh() {
        if (!initialized) return;
        invalidate("Chargement depuis Oracle…");
        try {
            boolean sales = SessionManager.hasPermission(Permission.SALES);
            if (sales) {
                Currency previous = currency.getValue();
                currency.getItems().setAll(service.currencies());
                if (previous != null && currency.getItems().contains(previous)) currency.setValue(previous);
                else currency.getSelectionModel().selectFirst();
            }
            boolean all = "Tout l'historique".equals(period.getValue());
            if (!all && (from.getValue()==null || to.getValue()==null))
                throw new IllegalArgumentException("Les deux dates sont nécessaires.");
            Filter f = new Filter(all ? null : from.getValue(), all ? null : to.getValue(), sales ? currency.getValue() : null);
            DashboardData data = service.load(f);
            render(data, f);
            snapshot = data; snapshotFilter = f;
            exportButton.setDisable(false);
            status.setText("Oracle • " + (all ? "Tout l'historique" : from.getValue()+" → "+to.getValue())
                    + " • Actualisé à " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        } catch (IllegalArgumentException ex) {
            invalidate(ex.getMessage());
        } catch (Exception ex) {
            LOG.log(Level.WARNING, "Dashboard load failed", ex);
            invalidate("Chargement impossible. Vérifiez Oracle et les migrations, puis actualisez.");
        }
    }

    private void render(DashboardData d, Filter f) {
        FlowPane cards = new FlowPane(12,12);
        String unit = f.currency() == null ? "" : " · " + f.currency();
        if (d.sales() != null) {
            cards.getChildren().addAll(kpi("Ventes facturées"+unit, money(d.sales().payable()), "Montant à payer avant retours"),
                    kpi("Encaissements déclarés"+unit, money(d.sales().paid()), "Montants saisis dans SALES"),
                    kpi("Reste dû déclaré"+unit, money(d.sales().due()), "Solde des factures sélectionnées"),
                    kpi("Factures"+unit, Long.toString(d.sales().count()), "Nombre de ventes"));
        }
        if (d.activeProducts()!=null)
            cards.getChildren().add(kpi("Produits actifs", d.activeProducts().toString(), "État actuel, hors filtre date"));
        for (Point p : d.activity()) {
            if (!p.label().equals("Ventes")) cards.getChildren().add(kpi(p.label(), p.value().toPlainString(), "Nombre de documents"));
        }
        results.getChildren().setAll(cards);
        var activity = new BarChart<String,Number>(new CategoryAxis(), new NumberAxis());
        activity.setLegendVisible(false); activity.setAnimated(false); activity.setPrefHeight(270);
        var series = new XYChart.Series<String,Number>();
        for (Point p : d.activity()) series.getData().add(point(p, false));
        activity.getData().add(series);
        if (d.sales()!=null) {
            LineChart<String,Number> trend = new LineChart<>(new CategoryAxis(),new NumberAxis());
            trend.setLegendVisible(false); trend.setAnimated(false); trend.setCreateSymbols(true); trend.setPrefHeight(270);
            var s = new XYChart.Series<String,Number>();
            for (Point p : d.trend()) s.getData().add(point(p, true));
            trend.getData().add(s);
            VBox trendPanel=panel("Évolution des ventes"+unit,
                    "Regroupement "+switch(f.bucket()) { case "YYYY" -> "annuel"; case "MM" -> "mensuel"; default -> "journalier"; }
                    +" • dates renseignées uniquement", d.trend().isEmpty() ? empty() : trend);
            VBox activityPanel=panel("Activité commerciale", "Documents • toutes devises", activity);
            ((CategoryAxis)activity.getXAxis()).setTickLabelRotation(-25);
            HBox chartRow=new HBox(14,trendPanel,activityPanel);
            trendPanel.setPrefWidth(580); activityPanel.setPrefWidth(400);
            HBox.setHgrow(trendPanel,Priority.ALWAYS);HBox.setHgrow(activityPanel,Priority.ALWAYS);
            results.getChildren().add(chartRow);
        } else results.getChildren().add(panel("Activité commerciale", "Nombre de documents • toutes devises", activity));
        if (d.sales()!=null) {
            HBox ranks = new HBox(14, panel("Top 5 produits"+unit, "Montant des lignes de vente", ranking(d.products())),
                    panel("Top 5 clients"+unit, "Montant facturé avant retours", ranking(d.customers())));
            for (Node n : ranks.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);
            results.getChildren().add(ranks);
        }
        Label note = new Label("Les retours ne sont pas déduits des montants de vente : leur devise et leur facture d'origine ne sont pas historisées. Aucune marge ou valorisation de stock n'est estimée.");
        note.setWrapText(true); note.getStyleClass().add("muted"); results.getChildren().add(note);
    }

    private XYChart.Data<String,Number> point(Point p, boolean monetary) {
        var data=new XYChart.Data<String,Number>(p.label(),p.value());
        Tooltip tip=new Tooltip(p.label()+" : "+(monetary?money(p.value()):p.value().toPlainString()));
        data.nodeProperty().addListener((obs,old,node)->{if(node!=null)Tooltip.install(node,tip);});
        if(data.getNode()!=null)Tooltip.install(data.getNode(),tip);
        return data;
    }

    private String money(BigDecimal value) { return amounts.format(value); }

    private VBox kpi(String title, String value, String hint) {
        Label t = new Label(title); t.getStyleClass().add("kpi-title"); t.setWrapText(true);
        Label v = new Label(value); v.getStyleClass().add("kpi-value"); v.setWrapText(true);
        Label h = new Label(hint); h.getStyleClass().add("muted"); h.setWrapText(true);
        VBox box = new VBox(6,t,v,h); box.getStyleClass().add("metric");
        box.setPrefWidth(225); box.setMinHeight(104);
        return box;
    }
    private VBox panel(String title,String detail,Node body) {
        Label t = new Label(title); t.getStyleClass().add("section-title"); t.setWrapText(true);
        Label h = new Label(detail); h.getStyleClass().add("muted"); h.setWrapText(true);
        VBox v = new VBox(7,t,h,body); v.getStyleClass().add("panel"); v.setMaxWidth(Double.MAX_VALUE);
        v.setMinWidth(0); VBox.setVgrow(body,Priority.ALWAYS); return v;
    }
    private Node empty() {
        Label l = new Label("Aucun résultat pour ces filtres."); l.getStyleClass().add("muted"); return l;
    }
    private Node ranking(List<Point> points) {
        if (points.isEmpty()) return empty();
        VBox list = new VBox(10);
        BigDecimal max = points.stream().map(p->p.value().abs()).max(BigDecimal::compareTo).orElse(BigDecimal.ONE);
        for (int i=0; i<points.size(); i++) {
            Point p = points.get(i);
            Label name = new Label((i+1)+". "+p.label()); name.setWrapText(true);
            Label value = new Label(money(p.value())); value.getStyleClass().add("rank-value");
            ProgressBar bar = new ProgressBar(max.signum()==0 ? 0 : p.value().abs().divide(max,8,java.math.RoundingMode.HALF_UP).doubleValue());
            bar.setMaxWidth(Double.MAX_VALUE);
            if (p.value().signum()<0) bar.getStyleClass().add("negative");
            VBox row = new VBox(4,name,value,bar);
            list.getChildren().add(row);
        }
        return list;
    }

    @FXML private void exportCsv() {
        if (snapshot == null || snapshotFilter == null) return;
        try { new service.UserManagementService().validateSession(); }
        catch (Exception ex) { invalidate("Session invalide ou Oracle indisponible."); return; }
        FileChooser fc = new FileChooser();
        fc.setTitle("Exporter les indicateurs"); fc.setInitialFileName("erp-dashboard.csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV","*.csv"));
        var file = fc.showSaveDialog(results.getScene().getWindow());
        if (file==null) return;
        try {
            StringBuilder csv = new StringBuilder("\uFEFFsection;indicateur;valeur\r\n");
            append(csv,"filtre","début", snapshotFilter.from()==null ? "historique" : snapshotFilter.from().toString());
            append(csv,"filtre","fin",snapshotFilter.to()==null ? "historique" : snapshotFilter.to().toString());
            if (snapshot.sales()!=null) {
                append(csv,"filtre","devise",snapshotFilter.currency().toString());
                append(csv,"ventes","factures", Long.toString(snapshot.sales().count()));
                append(csv,"ventes","facturé",snapshot.sales().payable().toPlainString());
                append(csv,"ventes","payé déclaré",snapshot.sales().paid().toPlainString());
                append(csv,"ventes","dû déclaré",snapshot.sales().due().toPlainString());
            }
            if (snapshot.activeProducts()!=null) append(csv,"catalogue","produits actifs (actuel)",snapshot.activeProducts().toString());
            for (Point p : snapshot.activity()) append(csv,"activité (toutes devises)",p.label(),p.value().toPlainString());
            for (Point p : snapshot.trend()) append(csv,"évolution ventes",p.label(),p.value().toPlainString());
            for (Point p : snapshot.products()) append(csv,"top produits",p.label(),p.value().toPlainString());
            for (Point p : snapshot.customers()) append(csv,"top clients",p.label(),p.value().toPlainString());
            Files.writeString(file.toPath(),csv,StandardCharsets.UTF_8);
            status.setText("Export CSV enregistré.");
        } catch (Exception e) {
            LOG.log(Level.WARNING,"Export failed",e); status.setText("Export impossible.");
        }
    }
    private static void append(StringBuilder b,String section,String name,String value) {
        b.append(quote(section)).append(';').append(quote(name)).append(';')
                .append(quote(value)).append("\r\n");
    }
    private static String quote(String s) {
        if (s == null) s="";
        // Avoid spreadsheet formula injection from names entered in the ERP.
        if (!s.isEmpty() && ("\t\r\n".indexOf(s.charAt(0))>=0 || (!s.stripLeading().isEmpty() && "=+-@".indexOf(s.stripLeading().charAt(0))>=0))
                && !s.matches("-?[0-9]+(\\.[0-9]+)?")) s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
}
