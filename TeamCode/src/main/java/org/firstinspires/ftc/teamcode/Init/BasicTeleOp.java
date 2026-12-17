package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;

/**
 * TeleOp básico: chasis, intake (un motor, "mI") y shooter. Sin torreta, sin odometría y sin PID.
 *
 * Gamepad 1:
 *   stick izq. = mover, stick der. = girar
 *   R1 = intake adentro, L1 = intake afuera
 *   X  = prender/apagar shooter
 *   dpad arriba / abajo = potencia del shooter +/- 0.05
 */
@TeleOp(name = "TeleOp Basico", group = "TeleOp")
public class BasicTeleOp extends LinearOpMode {

    private static final double INTAKE_POWER = 1.0;
    private static final double SHOOTER_START_POWER = 0.6;
    private static final double SHOOTER_STEP = 0.05;

    @Override
    public void runOpMode() {
        Chassis chassis = new Chassis(hardwareMap, telemetry, this);

        DcMotor intake = hardwareMap.get(DcMotor.class, "mI");
        intake.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        intake.setDirection(DcMotor.Direction.REVERSE);
        intake.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        DcMotor shooter = hardwareMap.get(DcMotor.class, "shooter");
        shooter.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        shooter.setDirection(DcMotor.Direction.REVERSE);
        shooter.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);

        double shooterPower = SHOOTER_START_POWER;
        boolean shooterOn = false;
        boolean lastX = false, lastUp = false, lastDown = false;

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

            // Shooter
            if (gamepad1.x && !lastX) shooterOn = !shooterOn;
            if (gamepad1.dpad_up && !lastUp) shooterPower = Math.min(1.0, shooterPower + SHOOTER_STEP);
            if (gamepad1.dpad_down && !lastDown) shooterPower = Math.max(0.0, shooterPower - SHOOTER_STEP);
            shooterPower = Math.round(shooterPower * 100.0) / 100.0;
            lastX = gamepad1.x;
            lastUp = gamepad1.dpad_up;
            lastDown = gamepad1.dpad_down;
            shooter.setPower(shooterOn ? shooterPower : 0.0);

            telemetry.addData("Shooter (X)", shooterOn ? "PRENDIDO" : "apagado");
            telemetry.addData("Potencia shooter (dpad)", "%.2f", shooterPower);
            telemetry.addData("Intake", intakePower > 0 ? "ADENTRO" : intakePower < 0 ? "AFUERA" : "-");
            telemetry.update();
        }

        chassis.stopChassis();
        intake.setPower(0.0);
        shooter.setPower(0.0);
    }
}
