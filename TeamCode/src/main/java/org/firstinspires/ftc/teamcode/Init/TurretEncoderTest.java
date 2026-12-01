package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;

/**
 * Prueba del encoder de la torreta. NUNCA le da potencia al motor: solo lee el encoder,
 * para girar la torreta a mano y ver cuántos ticks cuenta.
 *
 * Cómo usarlo:
 * 1. Pon la torreta apuntando AL FRENTE y corre este OpMode (el encoder se pone en 0 al iniciar).
 * 2. Gira la torreta A MANO exactamente media vuelta (de mirar al frente a mirar hacia atrás).
 * 3. Anota el número de "Ticks".
 */
@TeleOp(name = "Prueba Encoder Torreta", group = "Pruebas")
public class TurretEncoderTest extends LinearOpMode {

    @Override
    public void runOpMode() {
        DcMotorEx turret = hardwareMap.get(DcMotorEx.class, "turret");
        turret.setDirection(DcMotor.Direction.REVERSE); // igual que en el TeleOp principal
        turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
        turret.setPower(0.0);

        telemetry.addLine("Pon la torreta AL FRENTE y presiona START.");
        telemetry.update();
        waitForStart();

        // El cero es donde estaba la torreta al dar START.
        turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);

        while (opModeIsActive()) {
            // Nunca se le da potencia: la torreta queda libre para girarla a mano.
            int ticks = turret.getCurrentPosition();

            telemetry.addLine("Gira la torreta A MANO media vuelta (al frente -> atrás).");
            telemetry.addData("Ticks", ticks);
            telemetry.addData("Ticks por grado (si ya diste media vuelta)", "%.2f",
                    Math.abs(ticks) / 180.0);
            telemetry.addLine();
            telemetry.addLine("Mándale a Claude el número de Ticks con media vuelta.");
            telemetry.update();
        }
    }
}
