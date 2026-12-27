#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p out/host
: "${JAVA_HOME:?Set JAVA_HOME to a Linux JDK}"
${CXX:-c++} -std=c++17 -Wall -Wextra -Werror -O2 -Icore -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -fPIC -shared core/vision.cpp core/guided.cpp core/follow.cpp core/scene.cpp core/puzzle.cpp app/src/main/cpp/puzzle_jni.cpp app/src/main/cpp/bridge.cpp -o out/host/libcoach.so
J=app/src/main/java/dev/cubecoach/vision
"$JAVA_HOME/bin/javac" -d out/host $J/Engine.java tests/NativeCheck.java $J/Puzzle.java tests/PuzzleBridgeCheck.java $J/CornerMath.java $J/Scan.java $J/Optics.java $J/Ridge.java $J/VisualPose.java tests/CornerCheck.java tests/ScanCheck.java \
    $J/LiveGeometry.java $J/ScanPose.java $J/FaceAlignment.java tests/AlignmentCheck.java tests/LiveGeometryCheck.java tests/PoseCheck.java tests/FlowCheck.java tests/SolidFlowCheck.java $J/SideHint.java $J/Grip.java tests/SideHintCheck.java tests/GripCheck.java tests/GuideFlowCheck.java $J/Sight.java $J/SolidCapture.java tests/SolidCaptureCheck.java tests/RedCaseCheck.java tests/SightCheck.java \
    $J/Witness.java $J/Comfort.java $J/Flank.java $J/Motion.java $J/Follow.java tests/ComfortCheck.java tests/FlankCheck.java tests/MotionCheck.java tests/NaturalCheck.java $J/ModelPose.java tests/Model61Check.java tests/Flank61Check.java tests/Tilt61Check.java tests/Pipeline61Check.java tests/Cadence61Check.java tests/Guide70Check.java tests/Ridge70Check.java tests/Visual70Check.java tests/Replay70.java \
    $J/VisibleGrid.java $J/CaptureFusion.java $J/PartialGuide.java $J/CubeRegistration.java $J/PlaneCue.java tests/Visible80Check.java tests/Capture80Check.java tests/Partial80Check.java tests/Registration80Check.java tests/Replay80.java \
    $J/FrontTurn.java $J/FrontHold.java tests/Front12Check.java tests/Free13Check.java tests/Arc13Check.java tests/FreeStress.java tests/Pose12Check.java tests/Replay12.java $J/Guidance.java $J/PracticeHints.java tests/Recorded14Check.java tests/Hints14Check.java tests/Continuity10Check.java tests/Front90Check.java tests/Route90Check.java tests/Guidance10Check.java tests/OcclusionGuidanceCheck.java tests/Recorded11Check.java tests/Flat10Check.java tests/Front90Replay.java
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision.NativeCheck
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision.PuzzleBridgeCheck
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision.CornerCheck
"$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision.ScanCheck "$@"
for check in AlignmentCheck LiveGeometryCheck PoseCheck FlowCheck SolidFlowCheck SideHintCheck GripCheck GuideFlowCheck RedCaseCheck SolidCaptureCheck SightCheck ComfortCheck FlankCheck MotionCheck NaturalCheck Model61Check Flank61Check Tilt61Check Pipeline61Check Cadence61Check Guide70Check Ridge70Check Visual70Check Visible80Check Capture80Check Partial80Check Registration80Check Continuity10Check Front90Check Free13Check Arc13Check FreeStress Front12Check Pose12Check Route90Check Guidance10Check OcclusionGuidanceCheck Recorded11Check Recorded14Check Hints14Check Flat10Check; do
    "$JAVA_HOME/bin/java" -Djava.library.path=out/host -cp out/host dev.cubecoach.vision."$check"
done
