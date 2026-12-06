Kotlin Motion Visualization - README

ABOUT THIS IMPLEMENTATION

This implementation connects nine WIT Motion sensors to the OpenGL skeleton display in the Android app.

The sensors send rotation data to the app. The app uses that data to update the sensor markers and show movement on the screen.

THE NINE SENSORS

- FLU - Left upper arm
- RRU - Left forearm
- RLL - Right upper arm
- FRU - Right forearm
- FLL - Left thigh
- FRL - Left shin
- RLU - Right thigh
- RRL - Right shin
- BODY - Chest

FILES

Quaternion.kt
Contains the calculations used to work with sensor rotations.

SensorData.kt
Stores the data received from a sensor.

SensorIds.kt
Lists the nine sensor IDs and their body locations.

WitMotionManager.kt
Connects to the WIT Motion sensors and reads their data.

SkeletonController.kt
Uses the sensor data to work out where the markers should appear.

SkeletonGLView.kt
Draws the markers and connecting lines with OpenGL.

SensorSkeletonCoordinator.kt
Passes sensor data to the controller and sends the updated positions to the OpenGL view.

HOW THE PARTS WORK TOGETHER

1. The WIT sensors send data to the app.
2. WitMotionManager reads the data.
3. SensorSkeletonCoordinator passes the data to SkeletonController.
4. SkeletonController works out the marker positions.
5. SkeletonGLView displays the updated markers and lines.

WHAT IS STILL NEEDED

- Add the files to the main Android project and update the package names if needed.
- Include and set up the WIT Motion SDK.
- Set up Bluetooth permissions and connect to the sensors.
- Match each sensor to its correct ID using its Bluetooth address.
- Check that the sensor directions and body placements are correct.
- Test the rotation calculations and display with the actual sensors.
- Connect the OpenGL view to the app's screen. 

NOTES

The visualization displays the nine sensor markers and their connection, it is not a complete model.

