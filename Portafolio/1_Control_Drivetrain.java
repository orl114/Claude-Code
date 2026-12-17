List<LynxModule> allHubs = hardwareMap.getAll(LynxModule.class);
for (LynxModule module : allHubs) {
    module.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
}

double driveScale = gamepad1.a ? SHOOT_SPEED_SCALE : 1.0;
double hRad = Math.toRadians(headingDeg);
double fieldFwd   = -gamepad1.left_stick_y * driveScale;
double fieldRight =  gamepad1.left_stick_x * driveScale;
double robotFwd   = fieldFwd * Math.cos(hRad) - fieldRight * Math.sin(hRad);
double robotRight = fieldFwd * Math.sin(hRad) + fieldRight * Math.cos(hRad);
chassis.move2(-robotFwd, robotRight, gamepad1.right_stick_x * driveScale);

if (gamepad1.back && pinpoint != null) {
    pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, odomX, odomY, AngleUnit.DEGREES, 0));
    headingDeg = 0.0;
}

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
