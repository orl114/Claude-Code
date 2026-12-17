public class Robot {
    public DcMotorEx mI1;
    public DcMotorEx mI2;
}

public class Chassis {
    private final DcMotor rightFront, rightRear, leftFront, leftRear;
    public void move2(double forwardPower, double leftPower, double turnPower) { }
    public void driveRobotCentric(double forward, double right, double turnCW) { }
    public void stopChassis() { }
}

public class TurretAimer {
    public TurretAimer(HardwareMap hardwareMap, double goalX, double goalY) { }
    public void update(boolean poseOk, double x, double y, double headingDeg, double chassisTurnDps,
                       double manualPower, boolean center) { }
    public void stop() { }
}

Chassis chassis = new Chassis(hardwareMap, telemetry, this);
Robot robot = new Robot(hardwareMap, telemetry);
TurretAimer aimer = new TurretAimer(hardwareMap, GOAL_X_IN, GOAL_Y_IN);

Servo servo = hardwareMap.tryGet(Servo.class, SERVO_NAME);
GoBildaPinpointDriver pinpoint = hardwareMap.tryGet(GoBildaPinpointDriver.class, "pinpoint");
if (pinpoint == null) {
    List<GoBildaPinpointDriver> all = hardwareMap.getAll(GoBildaPinpointDriver.class);
    if (!all.isEmpty()) {
        pinpoint = all.get(0);
    }
}

while (opModeIsActive()) {
    pinpoint.update();
    aimer.update(pinpoint != null && poseOk, odomX, odomY, headingDeg, chassisTurnDps,
            manualTurret, gamepad2.dpad_down);
    shooter.setPower(lastShooterPower);
    chassis.move2(-robotFwd, robotRight, gamepad1.right_stick_x * driveScale);
    robot.mI1.setPower(mi1Power);
    robot.mI2.setPower(mi2Power);
    if (telemetryTimer.milliseconds() > 100) {
        telemetry.update();
        telemetryTimer.reset();
    }
}

boolean dpadUp = gamepad2.dpad_up;
if (dpadUp && !lastDpadUp) {
    turretEnabled = !turretEnabled;
}
lastDpadUp = dpadUp;

chassis.stopChassis();
robot.mI1.setPower(0.0);
robot.mI2.setPower(0.0);
shooter.setPower(0.0);
aimer.stop();

@TeleOp(name = "LimelightTurretR_Pinpoint", group = "TeleOp")
@Autonomous(name = "Auto Base Pinpoint", group = "Auto")
@TeleOp(name = "Tuning Shooter PID", group = "Pruebas")
@TeleOp(name = "Prueba Llantas Chasis", group = "Pruebas")
@TeleOp(name = "Prueba Encoder Torreta", group = "Pruebas")
@TeleOp(name = "Prueba Encoder Shooter", group = "Pruebas")
@TeleOp(name = "Prueba Servo Empuje", group = "Pruebas")
