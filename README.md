## Project Goal:
Create an Android Application to be used on an SM-T530 Android tablet which collects motion data from WITMotion 901BLECL sensors and visualizes said data in 3D as parts of a human wireframe.

We extended the main application code from the WITMotion SDK Old_Example code found here: https://github.com/WITMOTION/WitBluetooth_BWT901BLE5_0/tree/main/Android_Java/Old_Example/wit-example-ble5

To maintain compatibility with the SM-T530 tablet (which only supports up to deviceAPI v21) the Old_Example app was used.

## File Directory Tour:
### Main Code:
#### The main Android Application code (sensor data collection functionality extended from WIT Motion SDK):
<img width="1136" height="53" alt="image" src="https://github.com/user-attachments/assets/5152d1b4-4144-4ad6-96ce-4e41f4d128da" />
<img width="1901" height="544" alt="image" src="https://github.com/user-attachments/assets/b7f82908-dd3e-4c48-bfd0-40472d1ff672" />

#### The robust functional demo of data visualization with skeleton wireframe (sensor data visualization functionality with OpenGL ES 2.0):
<img width="1131" height="53" alt="image" src="https://github.com/user-attachments/assets/a30d3651-8daf-4e43-acb2-328a1538fac0" />
<img width="1907" height="729" alt="image" src="https://github.com/user-attachments/assets/cdb2f06c-384a-4714-8281-d415dbad7953" />

### Integration Testing Code, Mockups, and Prototyping
#### Mockup Kotlin Pages:
<img width="1133" height="50" alt="image" src="https://github.com/user-attachments/assets/ec39360c-6f92-411f-b029-ccd19ab415f4" />
<img width="1128" height="58" alt="image" src="https://github.com/user-attachments/assets/a4733ad7-3c26-44d4-88f1-85dbd5065c2e" />

#### Prototype Kotlin implementation of motion data visual using OpenGL ES 2.0:
<img width="1131" height="415" alt="image" src="https://github.com/user-attachments/assets/a355b58e-e6e9-4cc0-a6ef-379d4a9c5da1" />

## Other Helpful Resources
GitBook for Android SDK: https://wit-motion.gitbook.io/witmotion-sdk/ble-5.0-protocol/sdk/android_sdk-quick-start

Link to WIMotion Website for product: https://witmotion-sensor.com/collections/bluetooth-sensors/products/bluetooth-5-0-accelerometer-inclinometer-wt901blecl-mpu9250-9-axis-imu-sensor
