package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.Servo;

/**
 * Prueba de los servos uno por uno: EmpujeDerecho, EmpujeIzquierdo y tope.
 * Al dar START todos van a 0. Luego se mueve SOLO el servo elegido.
 *
 * Gamepad 1:
 *   LB / RB    = elegir servo (anterior / siguiente)
 *   dpad arriba = subir 0.05 la posición del servo elegido
 *   dpad abajo  = bajar 0.05
 *   A           = regresar el servo elegido a 0
 *
 * Anota la posición que te sirva de cada servo y pásala al TeleOp principal.
 */
@TeleOp(name = "Prueba Servos", group = "Pruebas")
public class ServosTest extends LinearOpMode {

    private static final String[] NAMES = {"EmpujeDerecho", "EmpujeIzquierdo", "tope"};
    private static final double STEP = 0.05;

    @Override
    public void runOpMode() {
        Servo[] servos = new Servo[NAMES.length];
        double[] pos = new double[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            servos[i] = hardwareMap.tryGet(Servo.class, NAMES[i]);
            telemetry.addData(NAMES[i], servos[i] != null ? "encontrado" : "!! NO ENCONTRADO");
        }
        telemetry.addLine("Al dar START todos los servos van a 0.");
        telemetry.update();

        waitForStart();

        for (int i = 0; i < NAMES.length; i++) {
            pos[i] = 0.0;
            if (servos[i] != null) servos[i].setPosition(0.0);
        }

        int selected = 0;
        boolean lastLB = false, lastRB = false, lastUp = false, lastDown = false, lastA = false;

        while (opModeIsActive()) {
            if (gamepad1.left_bumper && !lastLB) selected = (selected + NAMES.length - 1) % NAMES.length;
            if (gamepad1.right_bumper && !lastRB) selected = (selected + 1) % NAMES.length;

            boolean changed = false;
            if (gamepad1.dpad_up && !lastUp) {
                pos[selected] = Math.min(1.0, pos[selected] + STEP);
                changed = true;
            }
            if (gamepad1.dpad_down && !lastDown) {
                pos[selected] = Math.max(0.0, pos[selected] - STEP);
                changed = true;
            }
            if (gamepad1.a && !lastA) {
                pos[selected] = 0.0;
                changed = true;
            }
            // Redondeo para que no se acumulen errores (0.30000000004).
            pos[selected] = Math.round(pos[selected] * 100.0) / 100.0;
            if (changed && servos[selected] != null) {
                servos[selected].setPosition(pos[selected]);
            }

            lastLB = gamepad1.left_bumper;
            lastRB = gamepad1.right_bumper;
            lastUp = gamepad1.dpad_up;
            lastDown = gamepad1.dpad_down;
            lastA = gamepad1.a;

            telemetry.addLine("LB/RB elige | dpad arriba +0.05 | dpad abajo -0.05 | A = 0");
            for (int i = 0; i < NAMES.length; i++) {
                String marker = i == selected ? ">> " : "   ";
                telemetry.addData(marker + NAMES[i],
                        servos[i] == null ? "NO ENCONTRADO" : String.format("%.2f", pos[i]));
            }
            telemetry.update();
        }
    }
}
