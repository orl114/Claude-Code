// =====================================================================
// 3. SENSORES Y SISTEMA DE RETROALIMENTACIÓN
// Fragmentos de DriveIntakeSlideRPinpoint.java y TurretAimer.java
// =====================================================================

// --- goBILDA Pinpoint: offsets medidos desde el centro de giro ---
private static final double X_POD_OFFSET_MM = 139.7;
private static final double Y_POD_OFFSET_MM = -50.0;

pinpoint.setOffsets(X_POD_OFFSET_MM, Y_POD_OFFSET_MM, DistanceUnit.MM);
pinpoint.setEncoderResolution(GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_SWINGARM_POD);
pinpoint.resetPosAndIMU();

// --- Origen confirmado antes de moverse (máx. 0.3 s) ---
pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, 0, 0, AngleUnit.DEGREES, 0));
while (opModeIsActive() && settle.seconds() < 0.3) {
    pinpoint.update();
    Pose2D p0 = pinpoint.getPosition();
    if (Math.abs(p0.getX(DistanceUnit.INCH)) < 0.5
            && Math.abs(p0.getY(DistanceUnit.INCH)) < 0.5
            && Math.abs(p0.getHeading(AngleUnit.DEGREES)) < 1.0) {
        break;
    }
}

// --- Filtro de datos inválidos (NaN) ---
if (isFinite(px) && isFinite(py) && isFinite(ph)) {
    goodX = px;
    goodY = py;
    goodHeading = ph;
    poseOk = true;
}

// --- Encoder de la torreta: motor 312 RPM (537.7 ticks) con reducción 5:1 ---
public static final double TICKS_PER_DEGREE = 537.7 * 5.0 / 360.0;   // ≈ 7.47
turretAngle = turret.getCurrentPosition() / TICKS_PER_DEGREE;

// --- Encoder del shooter: RPM reales de la flywheel ---
private final double ENCODER_CPR = 28.0;
private final double ULTRA_RATIO = 2.89;            // caja de reducción
private final double MOTOR_PULLEY_TEETH = 32.0;     // banda 32T motor -> 31T flywheel
private final double FLYWHEEL_PULLEY_TEETH = 31.0;

double ticksPerSec = Math.abs(shooter.getVelocity());
return (ticksPerSec / ENCODER_CPR) * 60.0 / ULTRA_RATIO
        * MOTOR_PULLEY_TEETH / FLYWHEEL_PULLEY_TEETH;

// --- Filtro pasa-bajas exponencial (α = 0.4) sobre la lectura del encoder ---
private static final double SHOOTER_RPM_FILTER = 0.4;
shooterRpmFiltered += SHOOTER_RPM_FILTER * (getRPM() - shooterRpmFiltered);

// --- Compensación de voltaje de la batería ---
double rawVoltage = batteryVoltageSensor.getVoltage();
double voltageMultiplier = 12.0 / Math.max(rawVoltage, 8.0);
double calculatedPower = (feedForward + feedbackPID) * voltageMultiplier;
