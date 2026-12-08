package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;

/**
 * Prueba de las 4 llantas del chasis, UNA POR UNA, con los mismos nombres y signos que el
 * TeleOp y el autónomo ("FR", "BR", "FL", "BL").
 *
 * Robot levantado (llantas al aire). Mientras mantienes un botón, solo esa llanta recibe la
 * potencia que el TeleOp le manda para ir HACIA ADELANTE. Las 4 deberían girar hacia adelante.
 *
 * Gamepad 1:  X = adelante-izquierda (FL)   Y = adelante-derecha (FR)
 *             A = atrás-izquierda (BL)      B = atrás-derecha (BR)
 *             stick izquierdo arriba = las 4 juntas hacia adelante (como el TeleOp)
 *             stick derecho a la derecha = las 4 juntas girando a la derecha
 */
@TeleOp(name = "Prueba Llantas Chasis", group = "Pruebas")
public class ChassisMotorTest extends LinearOpMode {

    private static final double TEST_POWER = 0.3;

    @Override
    public void runOpMode() {
        DcMotorEx fr = hardwareMap.get(DcMotorEx.class, "FR");
        DcMotorEx br = hardwareMap.get(DcMotorEx.class, "BR");
        DcMotorEx fl = hardwareMap.get(DcMotorEx.class, "FL");
        DcMotorEx bl = hardwareMap.get(DcMotorEx.class, "BL");
        DcMotorEx[] all = {fr, br, fl, bl};
        for (DcMotorEx m : all) {
            m.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
            m.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
            m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        }

        telemetry.addLine("Levanta el robot. X=FL, Y=FR, A=BL, B=BR (cada una debe ir ADELANTE).");
        telemetry.update();
        waitForStart();

        while (opModeIsActive()) {
            // Signos del TeleOp para ir hacia adelante: derechas +, izquierdas -.
            double pFR = 0, pBR = 0, pFL = 0, pBL = 0;
            String test = "ninguna (mantén X, Y, A o B)";

            double fwd = -gamepad1.left_stick_y;
            double turnCW = gamepad1.right_stick_x;
            if (Math.abs(fwd) > 0.1 || Math.abs(turnCW) > 0.1) {
                fwd *= TEST_POWER;
                turnCW *= TEST_POWER;
                pFR = fwd - turnCW;
                pBR = fwd - turnCW;
                pFL = -fwd - turnCW;
                pBL = -fwd - turnCW;
                test = Math.abs(fwd) >= Math.abs(turnCW)
                        ? "LAS 4: deben ir todas hacia adelante"
                        : "LAS 4: el robot debe girar en su lugar (izquierdas adelante, derechas atrás)";
            } else if (gamepad1.x) {
                pFL = -TEST_POWER;
                test = "FL (adelante-izquierda)";
            } else if (gamepad1.y) {
                pFR = TEST_POWER;
                test = "FR (adelante-derecha)";
            } else if (gamepad1.a) {
                pBL = -TEST_POWER;
                test = "BL (atrás-izquierda)";
            } else if (gamepad1.b) {
                pBR = TEST_POWER;
                test = "BR (atrás-derecha)";
            }

            fr.setPower(pFR);
            br.setPower(pBR);
            fl.setPower(pFL);
            bl.setPower(pBL);

            telemetry.addData("Probando", test);
            telemetry.addLine("¿Gira hacia ADELANTE? Si va al revés, o se mueve OTRA llanta, avísame.");
            telemetry.addData("Potencia FL / FR", "%.2f / %.2f", pFL, pFR);
            telemetry.addData("Potencia BL / BR", "%.2f / %.2f", pBL, pBR);
            telemetry.addData("Encoder FL / FR", "%d / %d", fl.getCurrentPosition(), fr.getCurrentPosition());
            telemetry.addData("Encoder BL / BR", "%d / %d", bl.getCurrentPosition(), br.getCurrentPosition());
            telemetry.update();
        }
        for (DcMotorEx m : all) {
            m.setPower(0);
        }
    }
}
