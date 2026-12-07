## Project Goal:
Create an Android Application to be used on an SM-T530 Android tablet which collects motion data from WITMotion 901BLECL sensors and visualizes said data in 3D as parts of a human wireframe.

We extended the main application code from the WITMotion SDK Old_Example code found here: https://github.com/WITMOTION/WitBluetooth_BWT901BLE5_0/tree/main/Android_Java/Old_Example/wit-example-ble5

To maintain compatibility with the SM-T530 tablet (which only supports up to deviceAPI v21) the Old_Example app was used.

## File Directory Tour:
### Main Code:
#### The main Android Application code (sensor data collection functionality extended from WIT Motion SDK):
<img width="1331" height="69" alt="image" src="https://github.com/user-attachments/assets/ac452b45-7ec7-42d1-97bf-ab431a5c772c" />
<img width="1883" height="388" alt="image" src="https://github.com/user-attachments/assets/a9ca2700-37c6-49ca-b6e5-04bdd0033b24" />


#### The robust functional standalone demo of 3D data visualization with skeleton wireframe (sensor data visualization functionality with OpenGL ES 2.0):
<img width="1054" height="77" alt="image" src="https://github.com/user-attachments/assets/98d68db0-1871-497b-93f2-b85db4d5d50f" />
<img width="1890" height="546" alt="image" src="https://github.com/user-attachments/assets/e5d5c97b-27c3-4556-b916-6de3e2a70293" />


### Mockups, Prototyping, Integration Testing/Design Code
#### Mockup Kotlin Pages:
<img width="1133" height="50" alt="image" src="https://github.com/user-attachments/assets/ec39360c-6f92-411f-b029-ccd19ab415f4" />
<img width="1128" height="58" alt="image" src="https://github.com/user-attachments/assets/a4733ad7-3c26-44d4-88f1-85dbd5065c2e" />

#### Prototype and Integration Testing Kotlin implementation of motion data visual using OpenGL ES 2.0:
<img width="1131" height="415" alt="image" src="https://github.com/user-attachments/assets/a355b58e-e6e9-4cc0-a6ef-379d4a9c5da1" />

## Other Helpful Resources
GitBook for Android SDK: https://wit-motion.gitbook.io/witmotion-sdk/ble-5.0-protocol/sdk/android_sdk-quick-start

Link to WIMotion Website for product: https://witmotion-sensor.com/collections/bluetooth-sensors/products/bluetooth-5-0-accelerometer-inclinometer-wt901blecl-mpu9250-9-axis-imu-sensor
