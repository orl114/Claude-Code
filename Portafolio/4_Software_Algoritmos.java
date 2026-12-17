// =====================================================================
// 4. SOFTWARE Y ALGORITMOS DE CONTROL
// Fragmentos de DriveIntakeSlideRPinpoint.java, TurretAimer.java y ShooterTuningTeleOp.java
// =====================================================================

// ---------------------------------------------------------------------
// SHOOTER: PID + FEEDFORWARD
// ---------------------------------------------------------------------
double error = targetRPM - currentRPM;
// Derivada sobre la medición: sin picos al cambiar el objetivo
double derivative = dt > 0 ? -(currentRPM - lastRPM) / dt : 0.0;

// Recuperación con histéresis: entra con 3% de caída, sale a 1% del objetivo
if (!intakeFeeding) {
    recovering = false;
} else if (!recovering && currentRPM < targetRPM * (1.0 - RECOVERY_ENTER_FRACTION)) {
    recovering = true;
} else if (recovering && currentRPM >= targetRPM * (1.0 - RECOVERY_EXIT_FRACTION)) {
    recovering = false;
}

// Anti-windup: el integral solo acumula cerca del objetivo y su aporte está limitado
if (!recovering && Math.abs(error) < 150.0) {
    integralSum += error * dt;
    double maxIntegralSum = maxIntegralPowerContribution / kI;   // máx. 0.25 de potencia
    integralSum = Math.min(maxIntegralSum, Math.max(-maxIntegralSum, integralSum));
}

double feedForward = (kV * targetRPM) + kS;
double feedbackPID = (kP * error) + (kI * integralSum) + (kD * derivative);
double calculatedPower = (feedForward + feedbackPID) * voltageMultiplier;
calculatedPower = Math.min(1.0, Math.max(0.0, calculatedPower));

lastShooterPower = recovering ? RECOVERY_POWER : calculatedPower;
shooter.setPower(lastShooterPower);

// ---------------------------------------------------------------------
// TORRETA: APUNTADO AUTOMÁTICO (TurretAimer.java)
// ---------------------------------------------------------------------
private static final double TURRET_KP = 0.010;   // potencia por grado de error
private static final double TURRET_KF = 0.0027;  // potencia por °/s (~1 / vel. máxima 374°/s)
private static final double TURRET_KD = 0.003;   // potencia por °/s de diferencia de velocidad
private static final double DEADZONE_DEG = 1.0;
private static final double MIN_TURRET_POWER = 0.04;
private static final double MAX_TURRET_POWER = 0.8;

// Ángulo hacia la Hive con la posición del robot
double bearing = Math.toDegrees(Math.atan2(goalY - y, goalX - x));
double odomTarget = turretSign * AngleUnit.normalizeDegrees(bearing - headingDeg);

// Velocidad a la que cambia el objetivo (al girar o desplazarse el robot):
// la torreta se adelanta al movimiento en vez de ir detrás
double rate = AngleUnit.normalizeDegrees(rawTarget - lastRawTarget) / loopDt;
targetRate += 0.5 * (rate - targetRate);

// Un mismo rumbo se apunta con X o X±360°: se elige el que cabe en [-90°, +270°]
// y, si caben dos, el más cercano a la posición actual
double best = Double.NaN;
for (int k = -1; k <= 1; k++) {
    double c = AngleUnit.normalizeDegrees(rawTarget) + 360.0 * k;
    if (c >= ANGLE_MIN && c <= ANGLE_MAX
            && (Double.isNaN(best) || Math.abs(c - turretAngle) < Math.abs(best - turretAngle))) {
        best = c;
    }
}

// Ley de control: P + feedforward de velocidad + D
double error = turretTarget - turretAngle;
boolean inDeadzone = Math.abs(error) <= DEADZONE_DEG;
double velocityTerm = clamp(TURRET_KD * (feedRate - turretRate), MAX_VELOCITY_TERM);
power = (inDeadzone ? 0.0 : TURRET_KP * error) + TURRET_KF * feedRate + velocityTerm;
if (!inDeadzone && Math.abs(power) < MIN_TURRET_POWER && Math.abs(turretRate) < 5.0) {
    power = Math.signum(error) * MIN_TURRET_POWER;   // vence la fricción estática
}

// Muro suave: la potencia máxima baja en proporción al espacio que queda hasta el límite
double room = power > 0 ? ANGLE_MAX - turretAngle : turretAngle - ANGLE_MIN;
double maxOut = Math.max(0.0, room) * LIMIT_APPROACH_GAIN;
if (Math.abs(power) > maxOut) {
    power = Math.signum(power) * maxOut;
}

// Arranque suave: la potencia máxima sube de 0.3 a 0.8 en 1 s
double maxNow = Math.min(MAX_TURRET_POWER,
        SOFT_START_POWER + (MAX_TURRET_POWER - SOFT_START_POWER) * startTimer.seconds() / SOFT_START_S);
power = clamp(power, maxNow);

// Corte duro en los límites (protege el cableado, también en modo manual)
if ((turretAngle >= ANGLE_MAX && power > 0) || (turretAngle <= ANGLE_MIN && power < 0)) {
    power = 0.0;
}

// ---------------------------------------------------------------------
// INGENIERÍA DE SOFTWARE: clase compartida por TeleOp y autónomo
// ---------------------------------------------------------------------
TurretAimer aimer = new TurretAimer(hardwareMap, GOAL_X_IN, GOAL_Y_IN);
aimer.update(poseOk, odomX, odomY, headingDeg, chassisTurnDps, manualTurret, center);

// ---------------------------------------------------------------------
// HERRAMIENTA DE TUNING (ShooterTuningTeleOp.java)
// ---------------------------------------------------------------------
// LB/RB elige el parámetro, Y/A lo sube/baja, X/B cambia el tamaño del paso
if (gamepad1.left_bumper && !lastLB) selected = (selected + NAMES.length - 1) % NAMES.length;
if (gamepad1.right_bumper && !lastRB) selected = (selected + 1) % NAMES.length;
if (gamepad1.y && !lastY) values[selected] += steps[selected];
if (gamepad1.a && !lastA) values[selected] = Math.max(0.0, values[selected] - steps[selected]);
if (gamepad1.x && !lastX) steps[selected] *= 10.0;
if (gamepad1.b && !lastB) steps[selected] /= 10.0;

// Medición automática de cada tiro: caída mínima y tiempo de recuperación
if (!inDrop && rpmFiltered < targetRPM * 0.97) {
    inDrop = true;
    dropMin = rpmFiltered;
    dropTimer.reset();
} else if (inDrop) {
    dropMin = Math.min(dropMin, rpmFiltered);
    if (rpmFiltered >= targetRPM * 0.99) {
        inDrop = false;
        lastDropMin = dropMin;
        lastRecoveryS = dropTimer.seconds();
    }
}
