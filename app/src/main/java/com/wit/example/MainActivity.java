package com.wit.example;

import static com.inuker.bluetooth.library.Constants.STATUS_CONNECTED;
import static com.inuker.bluetooth.library.Constants.STATUS_DISCONNECTED;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.wit.example.ble5.interfaces.IBluetoothConnectStatusObserver;
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.BluetoothBLE;
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.BluetoothSPP;
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.WitBluetoothManager;
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.exceptions.BluetoothBLEException;
import com.wit.witsdk.sensor.modular.connector.modular.bluetooth.interfaces.IBluetoothFoundObserver;
import com.wit.witsdk.sensor.modular.device.exceptions.OpenDeviceException;
import com.wit.witsdk.sensor.modular.processor.constant.WitSensorKey;
import com.wit.example.ble5.Bwt901ble;
import com.wit.example.ble5.interfaces.IBwt901bleRecordObserver;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Collections;

// for CSV export :>
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

import android.os.Environment;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.BufferedWriter;
import java.io.IOException;
import java.util.List;

import android.content.Intent;

/**
 * 功能：主界面
 * Function: main interface
 * 说明：
 * Explanation：
 * 本程序是维特智能开发的蓝牙5.0sdk使用示例
 * This program is an example base on Bluetooth 5.0sdk developed by WitMotion
 * 本程序适用于维特智能以下产品
 * This program is applicable to the following products of WitMotion
 *  BWT901BLECL5.0
 *  BWT901BLE5.0
 *  WT901BLE5.0
 * 本程序只有一个页面，没有其它页面
 * This program has only one page and no other pages
 *
 * @author huangyajun
 * @date 2022/6/29 11:35
 */
public class MainActivity extends AppCompatActivity implements IBluetoothFoundObserver, IBwt901bleRecordObserver, IBluetoothConnectStatusObserver {

    /**
     * 日志标签
     * log tag
     */
    private static final String TAG = "MainActivity";

    /**
     * 设备列表
     * Device List
     */
    private List<Bwt901ble> bwt901bleList = new ArrayList<>();

    /**
     * 控制自动刷新线程是否工作
     * Controls whether the auto-refresh thread works
     */
    private boolean destroyed = true;

    // shared with UI thread for button
    private volatile boolean dataCollectionToggleValue = false;

    // a list of SensorData objects, one record per sensor per refresh cycle
    // in memory after collection stop
    private final List<SensorData> collectedData = Collections.synchronizedList(new ArrayList<>());

    // Example: get the number of records collected.
    private int getCollectedRecordCount() {
        return collectedData.size();
    }

    private List<SensorData> getCollectedDataSnapshot() {
        synchronized (collectedData) {
            return new ArrayList<>(collectedData);
        }
    }

    private File saveCollectedDataToCsv() {
        List<SensorData> snapshot = getCollectedDataSnapshot();

        File downloads = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
        );

        File directory = new File(downloads, "WIT_MOTION_RECORDINGS");

        if (!directory.exists() && !directory.mkdirs()) {
            Log.e(TAG, "Could not create directory: "
                    + directory.getAbsolutePath());
            return null;
        }

        String timestamp = new java.text.SimpleDateFormat(
                "yyyyMMdd_HHmmss",
                java.util.Locale.US
        ).format(new java.util.Date());

        File csvFile = new File(
                directory,
                "sensor_data_" + timestamp + ".csv"
        );

        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(
                        new FileOutputStream(csvFile),
                        java.nio.charset.StandardCharsets.UTF_8
                ))) {

            writeCsvContents(writer, snapshot);

            Log.d(TAG, "CSV saved: " + csvFile.getAbsolutePath());
            Log.d(TAG, "File exists: " + csvFile.exists());
            Log.d(TAG, "File size: " + csvFile.length() + " bytes");

            return csvFile;

        } catch (IOException e) {
            Log.e(TAG, "Failed to save CSV", e);
            return null;
        }
    }

    private void writeCsvContents(
            BufferedWriter writer,
            List<SensorData> snapshot
    ) throws IOException {

        writer.write(
                "timestamp_ms,device_name,accX,accY,accZ,"
                        + "asX,asY,asZ,angleX,angleY,angleZ,"
                        + "hX,hY,hZ,Q0,Q1,Q2,Q3,temperature,batteryPercentage,version"
        );
        writer.newLine();

        for (SensorData data : snapshot) {
            writer.write(
                    data.time + ","
                            + csvEscape(data.deviceName) + ","
                            + csvEscape(data.accX) + ","
                            + csvEscape(data.accY) + ","
                            + csvEscape(data.accZ) + ","
                            + csvEscape(data.asX) + ","
                            + csvEscape(data.asY) + ","
                            + csvEscape(data.asZ) + ","
                            + csvEscape(data.angleX) + ","
                            + csvEscape(data.angleY) + ","
                            + csvEscape(data.angleZ) + ","
                            + csvEscape(data.hX) + ","
                            + csvEscape(data.hY) + ","
                            + csvEscape(data.hZ) + ","
                            + csvEscape(data.Q0) + ","
                            + csvEscape(data.Q1) + ","
                            + csvEscape(data.Q2) + ","
                            + csvEscape(data.Q3) + ","
                            + csvEscape(data.temperature) + ","
                            + csvEscape(data.batteryPercentage) + ","
                            + csvEscape(data.version)
            );
            writer.newLine();
        }

        writer.flush();
    }

    // Escape CSV fields so commas, quotes, or newlines in values
    // don't corrupt the CSV structure.
    private String csvEscape(String value) {
        if (value == null) {
            return "";
        }

        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static class SensorData {
        String deviceName;
        long time;

        String accX;
        String accY;
        String accZ;

        String asX;
        String asY;
        String asZ;

        String angleX;
        String angleY;
        String angleZ;

        String hX;
        String hY;
        String hZ;

        String Q0;
        String Q1;
        String Q2;
        String Q3;

        String temperature;
        String batteryPercentage;
        String version;
    }


    private SensorData getSensorData(Bwt901ble bwt901ble, long tablet_time) {
        SensorData data = new SensorData();

        // device name
        data.deviceName = bwt901ble.getDeviceName();

        // parameter passed as the unified timestamp so that visualization can compute frame by frame
        data.time = tablet_time;

        // acceleration data keys
        data.accX = bwt901ble.getDeviceData(WitSensorKey.AccX);
        data.accY = bwt901ble.getDeviceData(WitSensorKey.AccY);
        data.accZ = bwt901ble.getDeviceData(WitSensorKey.AccZ);

        // angular velocity in XYZ
        data.asX = bwt901ble.getDeviceData(WitSensorKey.AsX);
        data.asY = bwt901ble.getDeviceData(WitSensorKey.AsY);
        data.asZ = bwt901ble.getDeviceData(WitSensorKey.AsZ);

        // Euler angles
        data.angleX = bwt901ble.getDeviceData(WitSensorKey.AngleX);
        data.angleY = bwt901ble.getDeviceData(WitSensorKey.AngleY);
        data.angleZ = bwt901ble.getDeviceData(WitSensorKey.AngleZ);

        // magnetometer values (compass heading in XYZ dimensions)
        data.hX = bwt901ble.getDeviceData(WitSensorKey.HX);
        data.hY = bwt901ble.getDeviceData(WitSensorKey.HY);
        data.hZ = bwt901ble.getDeviceData(WitSensorKey.HZ);

        // quaternion values (stabilized 3d values that do not have gimbal lock)
        data.Q0 = bwt901ble.getDeviceData((WitSensorKey.Q0));
        data.Q1 = bwt901ble.getDeviceData((WitSensorKey.Q1));
        data.Q2 = bwt901ble.getDeviceData((WitSensorKey.Q2));
        data.Q3 = bwt901ble.getDeviceData((WitSensorKey.Q3));

        // device temperature
        data.temperature = bwt901ble.getDeviceData(WitSensorKey.T);

        // battery life
        data.batteryPercentage = bwt901ble.getDeviceData(
                WitSensorKey.ElectricQuantityPercentage
        );

        // device version
        data.version = bwt901ble.getDeviceData(
                WitSensorKey.VersionNumber
        );

        return data;
    }

    /**
     * activity 创建时
     * activity when created
     *
     * @author huangyajun
     * @date 2022/6/29 8:43
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        try {
            WitBluetoothManager.requestPermissions(this);
            // 初始化蓝牙管理器，这里会申请蓝牙权限
            // Initialize the Bluetooth manager, here will apply for Bluetooth permissions
            WitBluetoothManager.initInstance(this);
        }catch (Exception e){
            Log.e("",e.getMessage());
            e.printStackTrace();
        }

        // 开始搜索按钮
        // start search button
        Button startSearchButton = findViewById(R.id.startSearchButton);
        startSearchButton.setOnClickListener((v) -> {
            startDiscovery();
        });

        // 停止搜索按钮
        // stop search button
        Button stopSearchButton = findViewById(R.id.stopSearchButton);
        stopSearchButton.setOnClickListener((v) -> {
            stopDiscovery();
        });

        // 加计校准按钮
        // Acceleration calibration button
        Button appliedCalibrationButton = findViewById(R.id.appliedCalibrationButton);
        appliedCalibrationButton.setOnClickListener((v) -> {
            handleAppliedCalibration();
        });

        // 开始磁场校准按钮
        // Start Magnetic Field Calibration button
        Button startFieldCalibrationButton = findViewById(R.id.startFieldCalibrationButton);
        startFieldCalibrationButton.setOnClickListener((v) -> {
            handleStartFieldCalibration();
        });

        // 结束磁场校准按钮
        // End Magnetic Field Calibration button
        Button endFieldCalibrationButton = findViewById(R.id.endFieldCalibrationButton);
        endFieldCalibrationButton.setOnClickListener((v) -> {
            handleEndFieldCalibration();
        });

        // 读取03寄存器按钮
        // Read 03 register button
        Button readReg03Button = findViewById(R.id.readReg03Button);
        readReg03Button.setOnClickListener((v) -> {
            handleReadReg03();
        });

        Button dataCollectionToggleButton = findViewById(R.id.dataCollectionToggle);
        dataCollectionToggleButton.setOnClickListener(v -> {
            dataCollectionToggleValue = !dataCollectionToggleValue;
            if (dataCollectionToggleValue) { // when data is not being collected
                dataCollectionToggleButton.setText("STOP DATA COLLECTION"); // change text display
                dataCollectionToggleButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.RED)); // set button color to red
                Log.d(TAG, "DATA COLLECTION IS TOGGLED ON");
            } else { // when data is being collected
                dataCollectionToggleButton.setText("BEGIN DATA COLLECTION"); // change text display
                dataCollectionToggleButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.GREEN)); // set button color to green
                Log.d(TAG, "DATA COLLECTION IS TOGGLED OFF...records collected: " + collectedData.size() );

                // Save all collected records.
                File csvFile = saveCollectedDataToCsv();

                if (csvFile != null) {
                    // Clear records only after successful saving.
                    synchronized (collectedData) {
                        collectedData.clear();
                    }

                    Log.d(TAG, "CSV saved successfully: " + csvFile.getAbsolutePath());

                    Toast.makeText(
                            this,
                            "Recording saved to: " + csvFile.getAbsolutePath(),
                            Toast.LENGTH_LONG
                    ).show();

                } else {
                    // Preserve collectedData so saving can be retried.
                    Log.e(TAG, "CSV save failed. Data retained in memory.");

                    Toast.makeText(
                            this,
                            "Save failed. Data retained in memory.",
                            Toast.LENGTH_LONG
                    ).show();
                }
            }
        });

        Button openSecondPageButton =
                findViewById(R.id.openSecondPageButton);

        openSecondPageButton.setOnClickListener(v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    SecondActivity.class
            );

            startActivity(intent);
        });

        // 自动刷新数据线程
        // Auto refresh data thread
        Thread thread = new Thread(this::refreshDataTh);
        destroyed = false;
        thread.start();
    }

    /**
     * activity perish
     *
     * @author huangyajun
     * @date 2022/6/29 13:59
     */
    @Override
    protected void onDestroy() {
        super.onDestroy();

    }

    /**
     * activity 销毁时
     * Start searching for devices
     *
     * @author huangyajun
     * @date 2022/6/29 10:04
     */
    public void startDiscovery() {

        // 开始搜索设备
        // Turn off all device
        for (int i = 0; i < bwt901bleList.size(); i++) {
            Bwt901ble bwt901ble = bwt901bleList.get(i);
            bwt901ble.removeRecordObserver(this);
            bwt901ble.close();
        }

        // 清除所有设备
        // Erase all devices
        bwt901bleList.clear();

        // 开始搜索蓝牙
        // Start searching for bluetooth
        try {
            // 获得蓝牙管理器
            // get bluetooth manager
            WitBluetoothManager bluetoothManager = WitBluetoothManager.getInstance();
            // 注册监听蓝牙
            // Monitor communication signals
            bluetoothManager.registerObserver(this);
            // 指定要搜索的蓝牙名称
            // Specify the Bluetooth name to search for
            WitBluetoothManager.DeviceNameFilter = Arrays.asList("WT");
            // 开始搜索
            // start search
            bluetoothManager.startDiscovery();
        } catch (BluetoothBLEException e) {
            e.printStackTrace();
        }
    }

    /**
     * 停止搜索设备
     * Stop searching for devices
     *
     * @author huangyajun
     * @date 2022/6/29 10:04
     */
    public void stopDiscovery() {
        // 停止搜索蓝牙
        // stop searching for bluetooth
        try {
            // 获得蓝牙管理器
            // acquire Bluetooth manager
            WitBluetoothManager bluetoothManager = WitBluetoothManager.getInstance();
            // 取消注册监听蓝牙
            // Cancel monitor communication signals
            bluetoothManager.removeObserver(this);
            // 停止搜索
            // stop searching
            bluetoothManager.stopDiscovery();
        } catch (BluetoothBLEException e) {
            e.printStackTrace();
        }
    }

    /**
     * 当搜到蓝牙5.0设备时会回调这个方法
     * This method will be called back when a Bluetooth 5.0 device is found
     *
     * @author huangyajun
     * @date 2022/6/29 8:46
     */
    @Override
    public void onFoundBle(BluetoothBLE bluetoothBLE) {
        // 创建蓝牙5.0传感器连接对象
        // Create a Bluetooth 5.0 sensor connection object
        Bwt901ble bwt901ble = new Bwt901ble(bluetoothBLE);

        // 避免重复连接
        // Avoid duplicate connections
        for (int i = 0; i < bwt901bleList.size(); i++) {
            if (Objects.equals(bwt901bleList.get(i).getDeviceName(), bwt901ble.getDeviceName())) {
                return;
            }
        }

        // 添加到设备列表
        // add to device list
        bwt901bleList.add(bwt901ble);

        // 注册状态监听
        // Registration status monitoring
        bwt901ble.registerStatusObserver(this);

        // 注册数据记录
        // Registration data record
        bwt901ble.registerRecordObserver(this);

        // 打开设备
        // Turn on the device
        try {
            bwt901ble.open();
        } catch (OpenDeviceException e) {
            // 打开设备失败
            // Failed to open device
            e.printStackTrace();
        }
    }

    /**
     * 当搜索到蓝牙2.0设备时会回调这个方法
     * This method will be called back when a Bluetooth 2.0 device is found
     *
     * @author huangyajun
     * @date 2022/6/29 10:01
     */
    @Override
    public void onFoundSPP(BluetoothSPP bluetoothSPP) {
        // 不做任何处理，这个示例程序只演示如何连接蓝牙5.0设备
        // Without doing any processing, this sample program only demonstrates how to connect a Bluetooth 5.0 device
    }

    /**
     * 找到双模蓝牙时
     * This method will be called back when data needs to be recorded
     *
     * @author huangyajun
     * @date 2023/5/18 18:15
     */
    @Override
    public void onFoundDual(BluetoothBLE bluetoothBLE) {

    }

    /**
     * 当需要记录数据时会回调这个方法
     * This method will be called back when data needs to be recorded
     *
     * @author huangyajun
     * @date 2022/6/29 8:46
     */
    @Override
    public void onRecord(Bwt901ble bwt901ble) {
        String deviceData = getDeviceData(bwt901ble);
        Log.d(TAG, "device data [ " + bwt901ble.getDeviceName() + "] = " + deviceData);
    }

    /**
     * 自动刷新数据线程
     *Auto refresh data thread
     *
     * @author huangyajun
     * @date 2022/6/29 13:41
     */
    private void refreshDataTh() {

        while (!destroyed) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }

            StringBuilder text = new StringBuilder();

            // all sensors share same timestamp
            long tabletTime = System.currentTimeMillis();

            // Take one snapshot of the toggle state per refresh cycle.
            boolean collectThisCycle = dataCollectionToggleValue;

            for (int i = 0; i < bwt901bleList.size(); i++) {
                // 让所有设备进行加计校准
                // Make all devices accelerometer calibrated
                Bwt901ble bwt901ble = bwt901bleList.get(i);
                String deviceData = getDeviceData(bwt901ble);
                text.append(deviceData);

                // Retrieve structured sensor readings.
                SensorData sensorData =
                        getSensorData(bwt901ble, tabletTime);

                // Only store records when collection is ON.
                if (collectThisCycle) {
                    collectedData.add(sensorData);
                }

                // Keep diagnostic logging if desired.
                Log.d(TAG, "Device: "  + sensorData.deviceName
                        + ", Time: "        + sensorData.time
                        + ", AccX: "        + sensorData.accX
                        + ", AccY: "        + sensorData.accY
                        + ", AccZ: "        + sensorData.accZ
                        + ", AsX: "         + sensorData.asX
                        + ", AsY: "         + sensorData.asY
                        + ", AsZ: "         + sensorData.asZ
                        + ", AngleX: "      + sensorData.angleX
                        + ", AngleY: "      + sensorData.angleY
                        + ", AngleZ: "      + sensorData.angleZ
                        + ", HX: "          + sensorData.hX
                        + ", HY: "          + sensorData.hY
                        + ", HZ: "          + sensorData.hZ
                        + ", Q0: "          + sensorData.Q0
                        + ", Q1: "          + sensorData.Q1
                        + ", Q2: "          + sensorData.Q2
                        + ", Q3: "          + sensorData.Q3
                        + ", Temperature: " + sensorData.temperature
                        + ", Battery: "     + sensorData.batteryPercentage
                        + ", Version: "     + sensorData.version
                );
            }

            TextView deviceDataTextView =
                    findViewById(R.id.deviceDataTextView);

            runOnUiThread(() ->
                    deviceDataTextView.setText(text.toString())
            );
        }
    }

    /**
     * 获得一个设备的数据
     * Get a device's data
     *
     * @author huangyajun
     * @date 2022/6/29 11:37
     */
    private String getDeviceData(Bwt901ble bwt901ble) {
        StringBuilder builder = new StringBuilder();
        builder.append(bwt901ble.getDeviceName()).append("\n");
        builder.append(bwt901ble.getDeviceData("time")).append("\n");
        builder.append(getString(R.string.accX)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AccX)).append("g \t");
        builder.append(getString(R.string.accY)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AccY)).append("g \t");
        builder.append(getString(R.string.accZ)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AccZ)).append("g \n");
        builder.append(getString(R.string.asX)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AsX)).append("°/s \t");
        builder.append(getString(R.string.asY)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AsY)).append("°/s \t");
        builder.append(getString(R.string.asZ)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AsZ)).append("°/s \n");
        builder.append(getString(R.string.angleX)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AngleX)).append("° \t");
        builder.append(getString(R.string.angleY)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AngleY)).append("° \t");
        builder.append(getString(R.string.angleZ)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.AngleZ)).append("° \n");
        builder.append(getString(R.string.hX)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.HX)).append("\t");
        builder.append(getString(R.string.hY)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.HY)).append("\t");
        builder.append(getString(R.string.hZ)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.HZ)).append("\n");
        builder.append(getString(R.string.q0)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.Q0)).append("\t");
        builder.append(getString(R.string.q1)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.Q1)).append("\t");
        builder.append(getString(R.string.q2)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.Q2)).append("\t");
        builder.append(getString(R.string.q3)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.Q3)).append("\n");
        builder.append(getString(R.string.t)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.T)).append("\n");
        builder.append(getString(R.string.electricQuantityPercentage)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.ElectricQuantityPercentage)).append("\n");
        builder.append(getString(R.string.versionNumber)).append(":").append(bwt901ble.getDeviceData(WitSensorKey.VersionNumber)).append("\n");
        return builder.toString();
    }

    /**
     * 让所有设备加计校准
     * Make all devices accelerometer calibrated
     *
     * @author huangyajun
     * @date 2022/6/29 10:25
     */
    private void handleAppliedCalibration() {
        for (int i = 0; i < bwt901bleList.size(); i++) {
            Bwt901ble bwt901ble = bwt901bleList.get(i);
            // 解锁寄存器
            // unlock register
            bwt901ble.unlockReg();
            // 发送命令
            // send command
            bwt901ble.appliedCalibration();
        }
        Toast.makeText(this, "OK", Toast.LENGTH_LONG).show();
    }

    /**
     * 让所有设备开始磁场校准
     * Let all devices begin magnetic field calibration
     *
     * @author huangyajun
     * @date 2022/6/29 10:25
     */
    private void handleStartFieldCalibration() {
        for (int i = 0; i < bwt901bleList.size(); i++) {
            Bwt901ble bwt901ble = bwt901bleList.get(i);
            // 解锁寄存器
            // unlock register
            bwt901ble.unlockReg();
            // 发送命令
            // send command
            bwt901ble.startFieldCalibration();
        }
        Toast.makeText(this, "OK", Toast.LENGTH_LONG).show();
    }

    /**
     * 让所有设备结束磁场校准
     * Let's all devices end the magnetic field calibration
     *
     * @author huangyajun
     * @date 2022/6/29 10:25
     */
    private void handleEndFieldCalibration() {
        for (int i = 0; i < bwt901bleList.size(); i++) {
            Bwt901ble bwt901ble = bwt901bleList.get(i);
            // 解锁寄存器
            // unlock register
            bwt901ble.unlockReg();
            // 发送命令
            // send command
            bwt901ble.endFieldCalibration();
        }
        Toast.makeText(this, "OK", Toast.LENGTH_LONG).show();
    }

    /**
     * 读取03寄存器的数据
     * Read 03 register data
     *
     * @author huangyajun
     * @date 2022/6/29 10:25
     */
    private void handleReadReg03() {
        for (int i = 0; i < bwt901bleList.size(); i++) {
            Bwt901ble bwt901ble = bwt901bleList.get(i);
            // 必须使用 sendProtocolData 方法，使用此方法设备才会将寄存器值读取上来
            // Must be used sendProtocolData method, and the device will read the register value when you using this method
            int waitTime = 200;
            // 发送指令的命令,并且等待200ms
            // The command to send the command, and wait 200ms
            bwt901ble.sendProtocolData(new byte[]{(byte) 0xff, (byte) 0xAA, (byte) 0x27, (byte) 0x03, (byte) 0x00}, waitTime);
            // 获得寄存器03的值
            //get the value of register 03
            String reg03Value = bwt901ble.getDeviceData("03");
            // 如果读上来了 reg03Value 就是寄存器的值，如果没有读上来可以将 waitTime 放大,或者多读几次
            // If it is read up, reg03Value is the value of the register. If it is not read up, you can enlarge waitTime, or read it several times.v
            Toast.makeText(this, bwt901ble.getDeviceName() + " reg03Value: " + reg03Value, Toast.LENGTH_LONG).show();
        }
    }

    // 传感器连接状态回调 Sensor connection status callback
    @Override
    public void onStatusChanged(String mac, int status) {
        // 已连接 Connected
        if(status == STATUS_CONNECTED){
            // System.out.println("Device is connected");
        }
        // 断开连接 Disconnect
        else if(status == STATUS_DISCONNECTED){
            // System.out.println("Device is disconnect");
        }
        else{}
    }
}