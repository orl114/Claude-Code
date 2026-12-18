package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;

/**
 * TeleOp básico: chasis, intake (un motor, "mI") y shooter. Sin torreta, sin odometría y sin PID.
 *
 * Gamepad 1:
 *   stick izq. = mover, stick der. = girar
 *   R1 = intake adentro, L1 = intake afuera
 * Gamepad 2:
 *   X = prender/apagar shooter
 *   dpad derecha / izquierda = RPM del shooter +/- 25
 *
 * El shooter usa el control de velocidad del propio motor (setVelocity), sin PID propio.
 * Las RPM son las de la FLYWHEEL (caja 2.89:1 y bandas 24T motor -> 32T flywheel).
 */
@TeleOp(name = "TeleOp Basico", group = "TeleOp")
public class BasicTeleOp extends LinearOpMode {

    private static final double INTAKE_POWER = 1.0;
    private static final double SHOOTER_START_RPM = 525.0; // = 700 RPM del motor
    private static final double RPM_STEP = 25.0;

    // RPM de la flywheel -> ticks por segundo del encoder del motor
    private static final double ENCODER_CPR = 28.0;
    private static final double ULTRA_RATIO = 2.89;
    private static final double MOTOR_PULLEY_TEETH = 24.0;
    private static final double FLYWHEEL_PULLEY_TEETH = 32.0;
    private static final double TICKS_PER_SEC_PER_RPM =
            ENCODER_CPR * ULTRA_RATIO * FLYWHEEL_PULLEY_TEETH / MOTOR_PULLEY_TEETH / 60.0;

    @Override
    public void runOpMode() {
        Chassis chassis = new Chassis(hardwareMap, telemetry, this);

        DcMotor intake = hardwareMap.get(DcMotor.class, "mI");
        intake.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        intake.setDirection(DcMotor.Direction.REVERSE);
        intake.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        DcMotorEx shooter = hardwareMap.get(DcMotorEx.class, "shooter");
        shooter.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        shooter.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        double targetRPM = SHOOTER_START_RPM;
        boolean shooterOn = false;
        boolean lastX = false, lastRight = false, lastLeft = false;

        telemetry.addLine("Listo. START para empezar.");
        telemetry.update();
        waitForStart();

        while (opModeIsActive()) {
            // Chasis
            chassis.move2(gamepad1.left_stick_y, gamepad1.left_stick_x, gamepad1.right_stick_x);

            // Intake
            double intakePower = 0.0;
            if (gamepad1.right_bumper) {
                intakePower = INTAKE_POWER;
            } else if (gamepad1.left_bumper) {
                intakePower = -INTAKE_POWER;
            }
            intake.setPower(intakePower);

            // Shooter (gamepad 2)
            if (gamepad2.x && !lastX) shooterOn = !shooterOn;
            if (gamepad2.dpad_right && !lastRight) targetRPM += RPM_STEP;
            if (gamepad2.dpad_left && !lastLeft) targetRPM = Math.max(0.0, targetRPM - RPM_STEP);
            lastX = gamepad2.x;
            lastRight = gamepad2.dpad_right;
            lastLeft = gamepad2.dpad_left;
            if (shooterOn) {
                shooter.setVelocity(targetRPM * TICKS_PER_SEC_PER_RPM);
            } else {
                shooter.setPower(0.0);
            }
            double actualRPM = Math.abs(shooter.getVelocity()) / TICKS_PER_SEC_PER_RPM;

            telemetry.addData("Shooter (X gamepad 2)", shooterOn ? "PRENDIDO" : "apagado");
            telemetry.addData("RPM objetivo / actual", "%.0f / %.0f", targetRPM, actualRPM);
            telemetry.addData("Intake", intakePower > 0 ? "ADENTRO" : intakePower < 0 ? "AFUERA" : "-");
            telemetry.update();
        }

        chassis.stopChassis();
        intake.setPower(0.0);
        shooter.setPower(0.0);
    }
}
