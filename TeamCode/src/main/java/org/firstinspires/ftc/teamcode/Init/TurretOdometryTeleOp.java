package org.firstinspires.ftc.teamcode.Init;

import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.lynx.LynxModule;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;

import java.util.List;

/**
 * Solo chasis + torreta. La torreta apunta a la Hive con la odometría (goBILDA Pinpoint),
 * sin cámara. El chasis es field-centric con el heading del mismo Pinpoint.
 *
 * Antes de dar INIT: torreta apuntando AL FRENTE (ahí se pone su cero).
 * Antes de dar START: robot en su marca del Loading Zone rojo, viendo la Hive.
 *
 * Gamepad 1: stick izq. = mover, stick der. = girar, A = lento,
 *            Y = recalibrar el frente (solo con el robot viendo hacia donde arrancó).
 * Gamepad 2: stick der. = torreta a mano (mientras lo mueves), dpad abajo = centrar torreta,
 *            dpad arriba = invertir el sentido de la torreta (si apunta al revés).
 */
@TeleOp(name = "Torreta Odometría", group = "TeleOp")
public class TurretOdometryTeleOp extends LinearOpMode {

    // ===== Cancha (pulgadas), respecto a donde arranca el robot =====
    // Origen = centro del robot al dar START. X = hacia el frente del robot al arrancar,
    // Y = hacia su izquierda. La Hive está 70" enfrente.
    private static final double GOAL_X_IN = 70.0;
    private static final double GOAL_Y_IN = 0.0;

    // ===== Pinpoint =====
    // Pod de adelante/atrás a 5.5" del centro hacia un lado; pod de los lados a 5 cm.
    private static final double X_POD_OFFSET_MM = 139.7;
    private static final double Y_POD_OFFSET_MM = -50.0;
    private static final GoBildaPinpointDriver.GoBildaOdometryPods POD_TYPE =
            GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_SWINGARM_POD;
    private static final GoBildaPinpointDriver.EncoderDirection X_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;
    private static final GoBildaPinpointDriver.EncoderDirection Y_POD_DIRECTION =
            GoBildaPinpointDriver.EncoderDirection.FORWARD;

    // ===== Torreta =====
    // Motor goBILDA 5203 de 312 RPM (537.7 ticks por vuelta) con engranes 120T/24T = 5:1.
    // Antes era de 1150 RPM (145.1 ticks). Velocidad máxima de la torreta: 312/5 = 62 RPM ≈ 374°/s.
    private static final double TICKS_PER_DEGREE = 537.7 * 5.0 / 360.0; // ≈ 7.47
    // true = con potencia positiva la torreta gira a la DERECHA (horario visto desde arriba).
    // Si apunta al lado contrario, se invierte en vivo con dpad arriba (gamepad 2).
    private static final boolean TURRET_POSITIVE_IS_CLOCKWISE = true;
    // Los cables aguantan ~340° por lado desde el frente.
    private static final double AIM_LIMIT_DEG = 300.0;  // hasta dónde apunta sola
    private static final double MAX_ANGLE_DEG = 330.0;  // corte de potencia (seguridad)

    private static final double KP = 0.010;    // potencia por grado de error
    private static final double KF = 0.0027;   // potencia por °/s que debe girar (~1 / vel. máxima)
    private static final double KD = 0.003;    // potencia por °/s de diferencia de velocidad
    private static final double MAX_VELOCITY_TERM = 0.3;
    private static final double DEADZONE_DEG = 1.0;
    private static final double MIN_POWER = 0.04;      // para vencer la fricción estando quieta
    private static final double MAX_POWER = 0.8;
    private static final double LIMIT_APPROACH_GAIN = 0.01; // frena al acercarse al límite
    private static final double MANUAL_POWER = 0.3;
    private static final double CENTER_KP = 0.01;
    private static final double CENTER_MAX_POWER = 0.3;
    private static final double SOFT_START_S = 1.0;     // la potencia máxima sube en este tiempo
    private static final double SOFT_START_POWER = 0.3; // potencia máxima al dar START

    // ===== Chasis =====
    private static final double SLOW_SCALE = 0.45;

    @Override
    public void runOpMode() {
        Chassis chassis = new Chassis(hardwareMap, telemetry, this);

        List<LynxModule> hubs = hardwareMap.getAll(LynxModule.class);
        for (LynxModule hub : hubs) {
            hub.setBulkCachingMode(LynxModule.BulkCachingMode.AUTO);
        }

        DcMotorEx turret = hardwareMap.get(DcMotorEx.class, "turret");
        turret.setDirection(DcMotor.Direction.REVERSE);
        turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        // Pinpoint con cualquier nombre: primero "pinpoint", si no, el que esté configurado.
        GoBildaPinpointDriver pinpoint = hardwareMap.tryGet(GoBildaPinpointDriver.class, "pinpoint");
        if (pinpoint == null) {
            List<GoBildaPinpointDriver> all = hardwareMap.getAll(GoBildaPinpointDriver.class);
            if (!all.isEmpty()) {
                pinpoint = all.get(0);
            }
        }
        if (pinpoint != null) {
            pinpoint.setOffsets(X_POD_OFFSET_MM, Y_POD_OFFSET_MM, DistanceUnit.MM);
            pinpoint.setEncoderResolution(POD_TYPE);
            pinpoint.setEncoderDirections(X_POD_DIRECTION, Y_POD_DIRECTION);
            pinpoint.resetPosAndIMU();
            telemetry.addLine("Odometría ENCONTRADA " + hardwareMap.getNamesOf(pinpoint));
        } else {
            telemetry.addLine("!! Odometría NO ENCONTRADA: agrega el goBILDA Pinpoint a la configuración.");
            telemetry.addLine("   Sin ella la torreta solo se mueve a mano.");
        }
        telemetry.addLine("Torreta AL FRENTE. Robot en su marca viendo la Hive. Luego START.");
        telemetry.update();

        waitForStart();

        // El origen es la posición de arranque. Se espera (máx. 0.3 s) a que el Pinpoint ya lo
        // reporte, para no apuntar con una posición vieja en las primeras vueltas.
        if (pinpoint != null) {
            pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, 0, 0, AngleUnit.DEGREES, 0));
            ElapsedTime settle = new ElapsedTime();
            while (opModeIsActive() && settle.seconds() < 0.3) {
                pinpoint.update();
                Pose2D p0 = pinpoint.getPosition();
                if (Math.abs(p0.getX(DistanceUnit.INCH)) < 0.5
                        && Math.abs(p0.getY(DistanceUnit.INCH)) < 0.5
                        && Math.abs(p0.getHeading(AngleUnit.DEGREES)) < 1.0) {
                    break;
                }
            }
        }

        double turretSign = TURRET_POSITIVE_IS_CLOCKWISE ? -1.0 : 1.0;
        boolean lastDpadUp = false;
        double lastRawTarget = 0.0;
        boolean haveLastTarget = false;
        double targetRate = 0.0;
        double turretRate = 0.0;
        double target = 0.0;
        ElapsedTime loopTimer = new ElapsedTime();
        ElapsedTime startTimer = new ElapsedTime();

        while (opModeIsActive()) {
            double dt = Math.max(loopTimer.seconds(), 1e-3);
            loopTimer.reset();

            // ===== Odometría =====
            double x = 0.0, y = 0.0, headingDeg = 0.0;
            if (pinpoint != null) {
                pinpoint.update();
                Pose2D pose = pinpoint.getPosition();
                x = pose.getX(DistanceUnit.INCH);
                y = pose.getY(DistanceUnit.INCH);
                headingDeg = pose.getHeading(AngleUnit.DEGREES);
            }

            // ===== Chasis field-centric =====
            double scale = gamepad1.a ? SLOW_SCALE : 1.0;
            if (gamepad1.y && pinpoint != null) {
                // Recalibra el frente: SOLO con el robot viendo hacia donde arrancó.
                pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, x, y, AngleUnit.DEGREES, 0));
                headingDeg = 0.0;
            }
            double h = Math.toRadians(headingDeg);
            double fieldFwd = -gamepad1.left_stick_y * scale;
            double fieldRight = gamepad1.left_stick_x * scale;
            double robotFwd = fieldFwd * Math.cos(h) - fieldRight * Math.sin(h);
            double robotRight = fieldFwd * Math.sin(h) + fieldRight * Math.cos(h);
            chassis.move2(-robotFwd, robotRight, gamepad1.right_stick_x * scale);

            // ===== Torreta =====
            boolean dpadUp = gamepad2.dpad_up;
            if (dpadUp && !lastDpadUp) {
                turretSign = -turretSign;
                haveLastTarget = false; // el objetivo cambia de lado: no medir un "salto" como velocidad
            }
            lastDpadUp = dpadUp;

            double angle = turret.getCurrentPosition() / TICKS_PER_DEGREE;
            turretRate += 0.3 * (turret.getVelocity() / TICKS_PER_DEGREE - turretRate);

            String mode;
            double power;
            if (Math.abs(gamepad2.right_stick_x) > 0.1) {
                mode = "MANUAL";
                power = gamepad2.right_stick_x * MANUAL_POWER;
                haveLastTarget = false; // al volver a apuntar, no medir velocidad con un dato viejo
            } else if (gamepad2.dpad_down) {
                mode = "CENTRANDO";
                power = Math.abs(angle) > 1.0 ? clamp(-angle * CENTER_KP, CENTER_MAX_POWER) : 0.0;
                haveLastTarget = false;
            } else if (pinpoint == null) {
                mode = "SIN ODOMETRÍA (solo manual)";
                power = 0.0;
            } else {
                mode = "APUNTANDO";
                // Dirección a la Hive respecto al frente del robot (antihorario positivo), pasada
                // a la convención de la torreta.
                double bearing = Math.toDegrees(Math.atan2(GOAL_Y_IN - y, GOAL_X_IN - x));
                double rawTarget = turretSign * AngleUnit.normalizeDegrees(bearing - headingDeg);

                // Qué tan rápido cambia ese ángulo (al girar o desplazarse el robot), para que la
                // torreta lo acompañe al mismo tiempo en vez de ir detrás.
                if (haveLastTarget) {
                    double rate = AngleUnit.normalizeDegrees(rawTarget - lastRawTarget) / dt;
                    targetRate += 0.5 * (rate - targetRate);
                } else {
                    targetRate = 0.0;
                }
                lastRawTarget = rawTarget;
                haveLastTarget = true;

                // Un mismo rumbo se apunta con X o X±360. Se usa el equivalente más cercano a donde
                // está la torreta, dentro de ±AIM_LIMIT_DEG: así no acumula vueltas en los cables.
                double best = Double.NaN;
                for (int k = -1; k <= 1; k++) {
                    double c = AngleUnit.normalizeDegrees(rawTarget) + 360.0 * k;
                    if (Math.abs(c) <= AIM_LIMIT_DEG
                            && (Double.isNaN(best) || Math.abs(c - angle) < Math.abs(best - angle))) {
                        best = c;
                    }
                }
                target = best;

                double error = target - angle;
                boolean inDeadzone = Math.abs(error) <= DEADZONE_DEG;
                double velocityTerm = clamp(KD * (targetRate - turretRate), MAX_VELOCITY_TERM);
                power = (inDeadzone ? 0.0 : KP * error) + KF * targetRate + velocityTerm;
                if (!inDeadzone && Math.abs(power) < MIN_POWER && Math.abs(turretRate) < 5.0) {
                    power = Math.signum(error) * MIN_POWER;
                }

                // Frena al acercarse al límite (no llega rápido y se pasa).
                if (Math.signum(power) == Math.signum(angle)) {
                    double maxOut = Math.max(0.0, AIM_LIMIT_DEG - Math.abs(angle)) * LIMIT_APPROACH_GAIN;
                    if (Math.abs(power) > maxOut) {
                        power = Math.signum(power) * maxOut;
                    }
                }
            }

            // Arranque suave y tope de potencia.
            double maxNow = Math.min(MAX_POWER,
                    SOFT_START_POWER + (MAX_POWER - SOFT_START_POWER) * startTimer.seconds() / SOFT_START_S);
            power = clamp(power, maxNow);

            // Corte de seguridad para los cables.
            if ((angle >= MAX_ANGLE_DEG && power > 0) || (angle <= -MAX_ANGLE_DEG && power < 0)) {
                power = 0.0;
            }
            turret.setPower(power);

            // ===== Telemetría =====
            telemetry.addData("Torreta", mode);
            telemetry.addData("Ángulo actual / objetivo", "%.0f° / %.0f°", angle, target);
            telemetry.addData("Odometría X / Y / heading", "%.1f\" / %.1f\" / %.0f°", x, y, headingDeg);
            telemetry.addData("Distancia a la Hive", "%.0f\"",
                    Math.hypot(GOAL_X_IN - x, GOAL_Y_IN - y));
            telemetry.addData("Sentido torreta (dpad arriba invierte)", turretSign < 0 ? "normal" : "invertido");
            telemetry.update();
        }

        chassis.stopChassis();
        turret.setPower(0.0);
    }

    private static double clamp(double value, double maxAbs) {
        return Math.max(-maxAbs, Math.min(maxAbs, value));
    }
}
