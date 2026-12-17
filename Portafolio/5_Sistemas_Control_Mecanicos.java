public static final double TICKS_PER_DEGREE = 537.7 * 5.0 / 360.0;
public static final double LIMIT_LEFT_DEG = 90.0;
public static final double LIMIT_RIGHT_DEG = 270.0;

turret = hardwareMap.get(DcMotorEx.class, "turret");
turret.setDirection(DcMotor.Direction.REVERSE);
turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

private final double ENCODER_CPR = 28.0;
private final double ULTRA_RATIO = 2.89;
private final double MOTOR_PULLEY_TEETH = 32.0;
private final double FLYWHEEL_PULLEY_TEETH = 31.0;

shooter = hardwareMap.get(DcMotorEx.class, "shooter");
shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
shooter.setDirection(DcMotor.Direction.REVERSE);
shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

mI1 = hardwareMap.get(DcMotorEx.class, "mI1");
mI1.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
mI1.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
mI2 = hardwareMap.get(DcMotorEx.class, "mI2");
mI2.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
mI2.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

if (gamepad1.right_bumper) {
    mi1Power = 1.0 * INTAKE_POWER_SCALE;
    mi2Power = 1.0 * INTAKE_POWER_SCALE;
} else if (gamepad1.left_bumper) {
    mi1Power = -1.0 * INTAKE_POWER_SCALE;
    mi2Power = -1.0 * INTAKE_POWER_SCALE;
}
if (gamepad1.right_trigger > 0.2) {
    mi1Power = 1.0 * INTAKE_POWER_SCALE;
} else if (gamepad1.left_trigger > 0.2) {
    mi1Power = -1.0 * INTAKE_POWER_SCALE;
}

private static final double SERVO_POS_Y = 0.0;
private static final double SERVO_POS_X = 0.70;
if (servo != null) {
    if (gamepad1.y) {
        servo.setPosition(SERVO_POS_Y);
    } else if (gamepad1.x) {
        servo.setPosition(SERVO_POS_X);
    }
}

if ((turretAngle >= ANGLE_MAX && power > 0) || (turretAngle <= ANGLE_MIN && power < 0)) {
    power = 0.0;
}
