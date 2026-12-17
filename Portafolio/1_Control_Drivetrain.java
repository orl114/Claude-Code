// =====================================================================
// 1. CONTROL DEL DRIVETRAIN
// Fragmentos de DriveIntakeSlideRPinpoint.java (TeleOp) y Chassis.java
// =====================================================================

// --- Bulk caching: todos los sensores del hub en una sola lectura por ciclo ---
List<LynxModule> allHubs = hardwareMap.getAll(LynxModule.class);
for (LynxModule module : allHubs) {
    module.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
}

// --- Field-centric: el joystick se rota con el heading de la odometría ---
double driveScale = gamepad1.a ? SHOOT_SPEED_SCALE : 1.0;   // modo lento: 45%
double hRad = Math.toRadians(headingDeg);
double fieldFwd   = -gamepad1.left_stick_y * driveScale;     // adelante de la CANCHA
double fieldRight =  gamepad1.left_stick_x * driveScale;     // derecha de la CANCHA
double robotFwd   = fieldFwd * Math.cos(hRad) - fieldRight * Math.sin(hRad);
double robotRight = fieldFwd * Math.sin(hRad) + fieldRight * Math.cos(hRad);
chassis.move2(-robotFwd, robotRight, gamepad1.right_stick_x * driveScale);

// --- Recalibración del heading en pleno partido (BACK) ---
if (gamepad1.back && pinpoint != null) {
    pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, odomX, odomY, AngleUnit.DEGREES, 0));
    headingDeg = 0.0;
}

// --- Cinemática inversa mecanum normalizada (Chassis.java) ---
// Si alguna llanta pasa de 1, todas se reducen en la misma proporción:
// así no se deforma la dirección del movimiento.
public void driveRobotCentric(double forward, double right, double turnCW) {
    double rf =  forward - right - turnCW;
    double rr =  forward + right - turnCW;
    double lf = -forward - right - turnCW;
    double lr = -forward + right - turnCW;

    double max = Math.max(1.0, Math.max(Math.max(Math.abs(rf), Math.abs(rr)),
            Math.max(Math.abs(lf), Math.abs(lr))));

    rightFront.setPower(rf / max);
    rightRear.setPower(rr / max);
    leftFront.setPower(lf / max);
    leftRear.setPower(lr / max);
}
