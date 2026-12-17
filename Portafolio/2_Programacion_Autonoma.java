// =====================================================================
// 2. PROGRAMACIÓN AUTÓNOMA
// Fragmentos de AutoPinpointBase.java
// =====================================================================

// --- Constantes del controlador de posición ---
private static final double DRIVE_KP = 0.08;   // potencia por pulgada de error
private static final double DRIVE_KI = 0.02;   // potencia por pulgada·segundo
private static final double DRIVE_KD = 0.012;  // frenado por pulgada/segundo
private static final double DRIVE_KS = 0.06;   // vence la fricción estática
private static final double DRIVE_MAX_POWER = 0.9;
private static final double TURN_MAX_POWER = 0.7;
private static final double POS_TOLERANCE_IN = 1.0;
private static final double HEADING_TOLERANCE_DEG = 2.0;
private static final double SETTLE_S = 0.15;       // tiempo dentro de tolerancia para darlo por bueno
private static final double STEP_TIMEOUT_S = 5.0;  // nunca se traba en un paso

// --- driveTo(): PID de posición en ejes de la cancha + PID de ángulo, al mismo tiempo ---
double ex = targetX - x;
double ey = targetY - y;
double distErr = Math.hypot(ex, ey);
double headingErr = AngleUnit.normalizeDegrees(targetHeading - heading);

// Integral solo cerca del objetivo (I-zone) y con tope (anti-windup)
if (distErr < DRIVE_I_ZONE_IN) {
    integralX += ex * dt;
    integralY += ey * dt;
} else {
    integralX = 0.0;
    integralY = 0.0;
}

// Derivada con la velocidad medida por el Pinpoint
double outX = DRIVE_KP * ex + DRIVE_KI * integralX - DRIVE_KD * velX;
double outY = DRIVE_KP * ey + DRIVE_KI * integralY - DRIVE_KD * velY;
if (!posOk) {
    outX += DRIVE_KS * ex / distErr;   // kS en la dirección del objetivo
    outY += DRIVE_KS * ey / distErr;
}

// Límite de velocidad conservando la dirección
double outMag = Math.hypot(outX, outY);
if (outMag > driveMaxPower) {
    outX *= driveMaxPower / outMag;
    outY *= driveMaxPower / outMag;
}

// De la cancha al marco del robot (permite trasladarse mientras gira)
double h = Math.toRadians(heading);
double forward =  outX * Math.cos(h) + outY * Math.sin(h);
double left    = -outX * Math.sin(h) + outY * Math.cos(h);

// PID de ángulo
double turnCCW = TURN_KP * headingErr + TURN_KI * integralH - TURN_KD * velH;
if (!headOk) {
    turnCCW += Math.signum(headingErr) * TURN_KS;
}

// --- Robustez: lecturas inválidas del sensor se descartan ---
boolean ok = !Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(h);

// --- Disparo por condición: el intake entra cuando el shooter llega a sus RPM ---
if (Double.isNaN(feedStart)
        && (rpmFiltered >= rpm - RPM_READY_TOLERANCE || t >= SPINUP_MAX_S)) {
    feedStart = t + FEED_DELAY_S;
}
boolean feeding = started && !feedPaused;
if (feeding) {
    fedTime += dt;   // solo cuenta el tiempo que de verdad alimentó
}

// --- Subsistemas en paralelo: la torreta se actualiza en cada ciclo del movimiento ---
aimTurret();
