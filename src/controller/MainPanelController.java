package controller;

import database.DbConnection;
import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

public class MainPanelController implements Initializable {

    @FXML private BorderPane borderPane;

    @FXML private Button dashboardBtn, addPurchase, purchaseDetail, addPurchaseReturn, purchaseReturnDetail,
            addSales, salesDetail, addSalesReturn, salesReturnDetail, stockViewBtn;

    @FXML private Label lblTotalPurchase, lblTotalSale, lblTotalReceipt, lblTotalPayment, lblNetProfit, lblStockValue;

    @FXML private AreaChart<String, Number> chartPurchase;
    @FXML private AreaChart<String, Number> chartSale;
    @FXML private LineChart<String, Number> chartReceipt;

    private List<Button> menus;
    private Node dashboardHomeView;
    private final Connection con;

    public MainPanelController() {
        DbConnection dbc = DbConnection.getDatabaseConnection();
        con = dbc.getConnection();
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        dashboardHomeView = borderPane.getCenter();
        menus = Arrays.asList(
                dashboardBtn, addPurchase, purchaseDetail, addPurchaseReturn, purchaseReturnDetail,
                addSales, salesDetail, addSalesReturn, salesReturnDetail, stockViewBtn
        );
        refreshDashboard();
    }

    public void refreshDashboard() {
        if (con == null) {
            return;
        }
        try {
            double[] purchases = fetchTotals("purchases");
            double[] purchaseReturns = fetchTotals("purchase_returns");
            double[] sales = fetchTotals("sales");
            double[] saleReturns = fetchTotals("sale_returns");
            double stockValuation = fetchStockValuation();

            double netPurchase = purchases[0] - purchaseReturns[0];
            double netSale = sales[0] - saleReturns[0];
            double netReceipt = sales[1] - saleReturns[1];
            double netPayment = purchases[1] - purchaseReturns[1];
            double netProfit = netSale - netPurchase;

            if (lblTotalPurchase != null) lblTotalPurchase.setText(formatAmount(netPurchase));
            if (lblTotalSale != null) lblTotalSale.setText(formatAmount(netSale));
            if (lblTotalReceipt != null) lblTotalReceipt.setText(formatAmount(netReceipt));
            if (lblTotalPayment != null) lblTotalPayment.setText(formatAmount(netPayment));
            if (lblNetProfit != null) lblNetProfit.setText(formatAmount(netProfit));
            if (lblStockValue != null) lblStockValue.setText(formatAmount(stockValuation));

            Map<LocalDate, double[]> dailyPurchase = fetchDailySeries("purchases");
            Map<LocalDate, double[]> dailyPurchaseRet = fetchDailySeries("purchase_returns");
            Map<LocalDate, double[]> dailySale = fetchDailySeries("sales");
            Map<LocalDate, double[]> dailySaleRet = fetchDailySeries("sale_returns");

            TreeSet<LocalDate> allDates = new TreeSet<>();
            allDates.addAll(dailyPurchase.keySet());
            allDates.addAll(dailyPurchaseRet.keySet());
            allDates.addAll(dailySale.keySet());
            allDates.addAll(dailySaleRet.keySet());

            if (allDates.isEmpty()) {
                allDates.add(LocalDate.now());
            }

            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM");

            XYChart.Series<String, Number> purchaseSeries = new XYChart.Series<>();
            purchaseSeries.setName("Purchase");

            XYChart.Series<String, Number> purchaseReturnSeries = new XYChart.Series<>();
            purchaseReturnSeries.setName("Purchase Return");

            XYChart.Series<String, Number> saleSeries = new XYChart.Series<>();
            saleSeries.setName("Sale");

            XYChart.Series<String, Number> saleReturnSeries = new XYChart.Series<>();
            saleReturnSeries.setName("Sales Return");

            XYChart.Series<String, Number> receiptSeries = new XYChart.Series<>();
            receiptSeries.setName("Receipt");

            XYChart.Series<String, Number> paymentSeries = new XYChart.Series<>();
            paymentSeries.setName("Payment");

            for (LocalDate d : allDates) {
                String label = d.format(fmt);
                double pAmt = dailyPurchase.containsKey(d) ? dailyPurchase.get(d)[0] : 0.0;
                double prAmt = dailyPurchaseRet.containsKey(d) ? dailyPurchaseRet.get(d)[0] : 0.0;
                double sAmt = dailySale.containsKey(d) ? dailySale.get(d)[0] : 0.0;
                double srAmt = dailySaleRet.containsKey(d) ? dailySaleRet.get(d)[0] : 0.0;

                double recAmt = (dailySale.containsKey(d) ? dailySale.get(d)[1] : 0.0)
                        - (dailySaleRet.containsKey(d) ? dailySaleRet.get(d)[1] : 0.0);
                double payAmt = (dailyPurchase.containsKey(d) ? dailyPurchase.get(d)[1] : 0.0)
                        - (dailyPurchaseRet.containsKey(d) ? dailyPurchaseRet.get(d)[1] : 0.0);

                purchaseSeries.getData().add(new XYChart.Data<>(label, pAmt));
                purchaseReturnSeries.getData().add(new XYChart.Data<>(label, prAmt));
                saleSeries.getData().add(new XYChart.Data<>(label, sAmt));
                saleReturnSeries.getData().add(new XYChart.Data<>(label, srAmt));
                receiptSeries.getData().add(new XYChart.Data<>(label, recAmt));
                paymentSeries.getData().add(new XYChart.Data<>(label, payAmt));
            }

            chartPurchase.getData().setAll(purchaseSeries, purchaseReturnSeries);
            chartSale.getData().setAll(saleSeries, saleReturnSeries);
            chartReceipt.getData().setAll(paymentSeries, receiptSeries);
        } catch (SQLException ex) {
            Logger.getLogger(MainPanelController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    private double[] fetchTotals(String tableName) throws SQLException {
        String sql = "SELECT NVL(SUM(total_payble_amount), 0) AS total_amt, "
                + "NVL(SUM(total_paid_amount), 0) AS paid_amt FROM " + tableName;
        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return new double[]{rs.getDouble("total_amt"), rs.getDouble("paid_amt")};
            }
        }
        return new double[]{0.0, 0.0};
    }

    private double fetchStockValuation() throws SQLException {
        String sql = "SELECT NVL(SUM(NVL(vs.quantity, 0) * NVL(i.purchase_price, 0)), 0) AS stock_val "
                + "FROM v_stock vs JOIN items i ON vs.item_id = i.item_id WHERE NVL(vs.active, 1) = 1";
        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble("stock_val") : 0.0;
        }
    }

    private Map<LocalDate, double[]> fetchDailySeries(String tableName) throws SQLException {
        Map<LocalDate, double[]> map = new LinkedHashMap<>();
        String sql = "SELECT TRUNC(invoice_date) AS dt, "
                + "NVL(SUM(total_payble_amount), 0) AS total_amt, "
                + "NVL(SUM(total_paid_amount), 0) AS paid_amt "
                + "FROM " + tableName + " "
                + "WHERE invoice_date IS NOT NULL "
                + "GROUP BY TRUNC(invoice_date) ORDER BY TRUNC(invoice_date)";
        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Date sqlDate = rs.getDate("dt");
                if (sqlDate != null) {
                    map.put(sqlDate.toLocalDate(), new double[]{rs.getDouble("total_amt"), rs.getDouble("paid_amt")});
                }
            }
        }
        return map;
    }

    private String formatAmount(double value) {
        if (Math.abs(value) >= 1000.0) {
            return String.format(Locale.US, "%,.0f", value);
        }
        return String.format(Locale.US, "%,.2f", value);
    }

    private void changeButtonBackground(ActionEvent e) {
        if (e == null || !(e.getSource() instanceof Button)) {
            return;
        }
        Button clickedButton = (Button) e.getSource();
        for (Button btn : menus) {
            if (btn == null) continue;
            if (clickedButton == btn) {
                btn.setStyle("-fx-text-fill:#f0f0f0;-fx-background-color:#2b2a26;-fx-font-weight:bold;");
            } else {
                btn.setStyle("-fx-text-fill:#f0f0f0;-fx-background-color:#404040;");
            }
        }
    }

    @FXML
    private void clear() {
        borderPane.setCenter(dashboardHomeView);
        refreshDashboard();
    }

    @FXML
    private void loadDashboardView(ActionEvent e) {
        borderPane.setCenter(dashboardHomeView);
        refreshDashboard();
        changeButtonBackground(e);
    }

    @FXML
    private void loadStockView(ActionEvent e) {
        loadFXML("StockView");
        changeButtonBackground(e);
    }

    @FXML
    private void logout(ActionEvent e) {
        try {
            Parent root = FXMLLoader.load(getClass().getResource("/view/LoginView.fxml"));
            Stage stage = (Stage) borderPane.getScene().getWindow();
            stage.setScene(new Scene(root));
            stage.centerOnScreen();
        } catch (IOException ex) {
            Logger.getLogger(MainPanelController.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    @FXML
    private void loadFXML(String fileName) {
        String path = "/view/" + fileName + ".fxml";
        URL resource = getClass().getResource(path);
        if (resource == null) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("ERP");
            alert.setHeaderText("Module non intégré");
            alert.setContentText("Fichier manquant : " + path);
            alert.showAndWait();
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(resource);
            Parent parent = loader.load();
            borderPane.setCenter(parent);
        } catch (Exception ex) {
            ex.printStackTrace();
            Throwable cause = ex;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("ERP - Erreur");
            alert.setHeaderText("Erreur de chargement : " + fileName);
            alert.setContentText(cause.toString());
            alert.showAndWait();
        }
    }

    @FXML
    private void close() {
        Stage stage = (Stage) borderPane.getScene().getWindow();
        stage.close();
    }

    @FXML
    private void loadAddSalesView(ActionEvent e) {
        loadFXML("AddSalesView");
        changeButtonBackground(e);
    }

    @FXML
    private void loadListSalesView(ActionEvent e) {
        loadFXML("ListSalesView");
        changeButtonBackground(e);
    }

    @FXML
    private void loadAddSalesReturnView(ActionEvent e) {
        loadFXML("AddSalesReturnView");
        changeButtonBackground(e);
    }

    @FXML
    private void loadListSalesReturnView(ActionEvent e) {
        loadFXML("ListSalesReturnView");
        changeButtonBackground(e);
    }

    @FXML
    private void loadAddPurchaseView(ActionEvent e) {
        loadFXML("AddPurchaseView");
        changeButtonBackground(e);
    }

    @FXML
    private void loadListPurchaseView(ActionEvent e) {
        loadFXML("ListPurchaseView");
        changeButtonBackground(e);
    }

    @FXML
    private void loadAddPurchaseReturnView(ActionEvent e) {
        loadFXML("AddPurchaseReturnView");
        changeButtonBackground(e);
    }

    @FXML
    private void loadListPurchaseReturnView(ActionEvent e) {
        loadFXML("ListPurchaseReturnView");
        changeButtonBackground(e);
    }

    public void loadEditSalesView(ActionEvent e) {
        loadFXML("ListSalesView");
        changeButtonBackground(e);
    }

    public void loadEditPurchaseView(ActionEvent e) {
        loadFXML("ListPurchaseView");
        changeButtonBackground(e);
    }
}