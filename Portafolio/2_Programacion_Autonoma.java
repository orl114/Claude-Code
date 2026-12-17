private static final double DRIVE_KP = 0.08;
private static final double DRIVE_KI = 0.02;
private static final double DRIVE_KD = 0.012;
private static final double DRIVE_KS = 0.06;
private static final double DRIVE_MAX_POWER = 0.9;
private static final double TURN_MAX_POWER = 0.7;
private static final double POS_TOLERANCE_IN = 1.0;
private static final double HEADING_TOLERANCE_DEG = 2.0;
private static final double SETTLE_S = 0.15;
private static final double STEP_TIMEOUT_S = 5.0;

double ex = targetX - x;
double ey = targetY - y;
double distErr = Math.hypot(ex, ey);
double headingErr = AngleUnit.normalizeDegrees(targetHeading - heading);

if (distErr < DRIVE_I_ZONE_IN) {
    integralX += ex * dt;
    integralY += ey * dt;
} else {
    integralX = 0.0;
    integralY = 0.0;
}

double outX = DRIVE_KP * ex + DRIVE_KI * integralX - DRIVE_KD * velX;
double outY = DRIVE_KP * ey + DRIVE_KI * integralY - DRIVE_KD * velY;
if (!posOk) {
    outX += DRIVE_KS * ex / distErr;
    outY += DRIVE_KS * ey / distErr;
}

double outMag = Math.hypot(outX, outY);
if (outMag > driveMaxPower) {
    outX *= driveMaxPower / outMag;
    outY *= driveMaxPower / outMag;
}

double h = Math.toRadians(heading);
double forward =  outX * Math.cos(h) + outY * Math.sin(h);
double left    = -outX * Math.sin(h) + outY * Math.cos(h);

double turnCCW = TURN_KP * headingErr + TURN_KI * integralH - TURN_KD * velH;
if (!headOk) {
    turnCCW += Math.signum(headingErr) * TURN_KS;
}

boolean ok = !Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(h);

if (Double.isNaN(feedStart)
        && (rpmFiltered >= rpm - RPM_READY_TOLERANCE || t >= SPINUP_MAX_S)) {
    feedStart = t + FEED_DELAY_S;
}
boolean feeding = started && !feedPaused;
if (feeding) {
    fedTime += dt;
}

while (opModeIsActive() && stepTimer.seconds() < STEP_TIMEOUT_S) {
    aimTurret();
    Pose2D pose = pinpoint.getPosition();
}

private void aimTurret() {
    pinpoint.update();
    Pose2D pose = pinpoint.getPosition();
    double x = pose.getX(DistanceUnit.INCH);
    double y = pose.getY(DistanceUnit.INCH);
    double h = pose.getHeading(AngleUnit.DEGREES);
    boolean ok = !Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(h);
    aimer.update(ok, x, y, h, pinpoint.getHeadingVelocity(UnnormalizedAngleUnit.DEGREES),
            Double.NaN, false);
}
