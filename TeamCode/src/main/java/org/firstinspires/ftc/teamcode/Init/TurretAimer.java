package org.firstinspires.ftc.teamcode.Init;

import com.acmerobotics.dashboard.config.Config;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;

/**
 * Torreta que apunta sola a la Hive con la odometría (Pinpoint). La usan el TeleOp y el
 * autónomo, así las dos se comportan igual.
 *
 * Torreta AL FRENTE al dar INIT: ahí se pone su cero.
 * Alcance: LIMIT_LEFT_DEG hacia la izquierda y LIMIT_RIGHT_DEG hacia la derecha.
 *
 * Los valores "public static" se pueden ajustar en vivo desde FTC Dashboard (sección TurretAimer).
 */
@Config
public class TurretAimer {

    // ===== Ajustes rápidos (Dashboard) =====
    // MOTOR_REVERSED: si con el stick derecho del gamepad 2 hacia la DERECHA la torreta gira a la
    // IZQUIERDA, cámbialo (se aplica al volver a dar INIT). Así se arregla que la torreta gire hacia
    // el mismo lado que el robot en vez de al contrario.
    public static boolean MOTOR_REVERSED = true;
    // AIM_INVERTED: si la torreta gira bien con el stick pero al girar el robot apunta al lado
    // equivocado (la odometría mide el giro al revés), cámbialo. Se aplica al instante.
    public static boolean AIM_INVERTED = false;

    // ===== Mecánica =====
    // Motor goBILDA 5203 de 312 RPM (537.7 ticks por vuelta) con engranes 120T/24T = 5:1.
    // Antes era de 1150 RPM (145.1 ticks). Velocidad máxima de la torreta: 312/5 = 62 RPM ≈ 374°/s.
    public static final double TICKS_PER_DEGREE = 537.7 * 5.0 / 360.0; // ≈ 7.47
    // true = con potencia positiva la torreta gira a la DERECHA (horario visto desde arriba).
    public static final boolean TURRET_POSITIVE_IS_CLOCKWISE = true;

    // ===== Límites (grados desde el frente) =====
    public static final double LIMIT_LEFT_DEG = 90.0;
    public static final double LIMIT_RIGHT_DEG = 270.0;
    // En grados del encoder (positivo = potencia positiva).
    private static final double ANGLE_MAX = TURRET_POSITIVE_IS_CLOCKWISE ? LIMIT_RIGHT_DEG : LIMIT_LEFT_DEG;
    private static final double ANGLE_MIN = TURRET_POSITIVE_IS_CLOCKWISE ? -LIMIT_LEFT_DEG : -LIMIT_RIGHT_DEG;

    // ===== Control =====
    // Con el motor de 312 RPM la torreta es más lenta: KP más alto para que no se quede atrás.
    public static double TURRET_KP = 0.035;  // potencia por grado de error (antes 0.02)
    public static double TURRET_KF = 0.0027; // potencia por °/s que debe girar (~1 / vel. máxima)
    public static double TURRET_KD = 0.0015; // frena por °/s de diferencia de velocidad (antes 0.003: frenaba de más)
    public static double MAX_VELOCITY_TERM = 0.3;
    private static final double DEADZONE_DEG = 1.0;
    public static double MIN_TURRET_POWER = 0.06;  // para vencer la fricción estando quieta (antes 0.04)
    public static double MAX_TURRET_POWER = 1.0;  // antes 0.8
    public static double LIMIT_APPROACH_GAIN = 0.015; // frena al acercarse al límite (antes 0.01)
    private static final double CENTER_KP = 0.01;
    private static final double CENTER_MAX_POWER = 0.3;
    private static final double SOFT_START_S = 1.0;     // la potencia máxima sube en este tiempo
    private static final double SOFT_START_POWER = 0.3; // potencia máxima al arrancar


    private final DcMotorEx turret;
    private final double goalX, goalY;

    private double turretSign = TURRET_POSITIVE_IS_CLOCKWISE ? -1.0 : 1.0;
    private double lastRawTarget = 0.0;
    private boolean haveLastTarget = false;
    private double targetRate = 0.0;
    private double turretRate = 0.0;
    private double turretAngle = 0.0;
    private final double angleOffsetDeg; // ángulo de la torreta cuando el encoder estaba en 0
    private double turretTarget = 0.0;
    private String mode = "-";


    private final ElapsedTime loopTimer = new ElapsedTime();
    private final ElapsedTime startTimer = new ElapsedTime();

    /** goalX/goalY: posición de la Hive en pulgadas, respecto a donde arranca el robot. */
    public TurretAimer(HardwareMap hardwareMap, double goalX, double goalY) {
        this(hardwareMap, goalX, goalY, 0.0);
    }

    /**
     * startAngleDeg: ángulo en el que ESTÁ la torreta al crearla (0 = al frente). Lo usa el TeleOp
     * cuando viene del autónomo, porque la torreta puede haberse quedado girada.
     */
    public TurretAimer(HardwareMap hardwareMap, double goalX, double goalY, double startAngleDeg) {
        this.angleOffsetDeg = startAngleDeg;
        this.goalX = goalX;
        this.goalY = goalY;
        turret = hardwareMap.get(DcMotorEx.class, "turret");
        turret.setDirection(MOTOR_REVERSED ? DcMotor.Direction.REVERSE : DcMotor.Direction.FORWARD);
        turret.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        turret.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        turret.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        turret.setPower(0.0);

    }

    /** Llamar justo después de waitForStart(). */
    public void start() {
        loopTimer.reset();
        startTimer.reset();
    }

    /** Invierte el sentido de apuntado (por si apunta al lado contrario). */
    public void flipSign() {
        turretSign = -turretSign;
        haveLastTarget = false; // el objetivo cambia de lado: no medir un "salto" como velocidad
    }

    /**
     * Una vuelta de control.
     * poseOk: la odometría tiene una posición válida (si no, la torreta se queda quieta).
     * manualPower: potencia a mano (NaN = sin control manual).
     * center: true = llevar la torreta al frente.
     */
    public void update(boolean poseOk, double x, double y, double headingDeg, double chassisTurnDps,
                       double manualPower, boolean center) {
        double loopDt = Math.max(loopTimer.seconds(), 1e-3);
        loopTimer.reset();

        turretAngle = turret.getCurrentPosition() / TICKS_PER_DEGREE + angleOffsetDeg;
        turretRate += 0.3 * (turret.getVelocity() / TICKS_PER_DEGREE - turretRate);

        // Dirección a la Hive según la odometría, en grados de torreta.
        double odomTarget = 0.0;
        if (poseOk) {
            double bearing = Math.toDegrees(Math.atan2(goalY - y, goalX - x));
            double sign = AIM_INVERTED ? -turretSign : turretSign;
            odomTarget = sign * AngleUnit.normalizeDegrees(bearing - headingDeg);
        }

        double power;
        if (!Double.isNaN(manualPower)) {
            mode = "MANUAL";
            power = manualPower;
            haveLastTarget = false; // al volver a apuntar, no medir velocidad con un dato viejo
        } else if (center) {
            mode = "CENTRANDO";
            power = Math.abs(turretAngle) > 1.0 ? clamp(-turretAngle * CENTER_KP, CENTER_MAX_POWER) : 0.0;
            haveLastTarget = false;
        } else if (!poseOk) {
            mode = "ESPERANDO ODOMETRÍA (quieta)";
            power = 0.0;
            haveLastTarget = false;
        } else {
            mode = "APUNTANDO";
            double rawTarget = odomTarget;

            // Qué tan rápido cambia ese ángulo (al girar o desplazarse el robot), para que la
            // torreta lo acompañe al mismo tiempo en vez de ir detrás.
            if (haveLastTarget) {
                double rate = AngleUnit.normalizeDegrees(rawTarget - lastRawTarget) / loopDt;
                targetRate += 0.5 * (rate - targetRate);
            } else {
                targetRate = 0.0;
            }
            lastRawTarget = rawTarget;
            haveLastTarget = true;

            // Un mismo rumbo se apunta con X o X±360. Se usa el equivalente que cabe entre los
            // límites (si caben dos, el más cercano a donde está la torreta).
            double best = Double.NaN;
            for (int k = -1; k <= 1; k++) {
                double c = AngleUnit.normalizeDegrees(rawTarget) + 360.0 * k;
                if (c >= ANGLE_MIN && c <= ANGLE_MAX
                        && (Double.isNaN(best) || Math.abs(c - turretAngle) < Math.abs(best - turretAngle))) {
                    best = c;
                }
            }
            double feedRate = targetRate;
            if (Double.isNaN(best)) {
                // Sin un objetivo válido: se queda donde está, nunca se va a un tope.
                mode = "SIN OBJETIVO VÁLIDO (quieta)";
                best = turretAngle;
                feedRate = 0.0;
                haveLastTarget = false;
            }
            turretTarget = best;

            double error = turretTarget - turretAngle;
            boolean inDeadzone = Math.abs(error) <= DEADZONE_DEG;
            double velocityTerm = clamp(TURRET_KD * (feedRate - turretRate), MAX_VELOCITY_TERM);
            power = (inDeadzone ? 0.0 : TURRET_KP * error) + TURRET_KF * feedRate + velocityTerm;
            if (!inDeadzone && Math.abs(power) < MIN_TURRET_POWER && Math.abs(turretRate) < 5.0) {
                power = Math.signum(error) * MIN_TURRET_POWER;
            }

            // Frena al acercarse a cada límite (no llega rápido y se pasa).
            double room = power > 0 ? ANGLE_MAX - turretAngle : turretAngle - ANGLE_MIN;
            double maxOut = Math.max(0.0, room) * LIMIT_APPROACH_GAIN;
            if (Math.abs(power) > maxOut) {
                power = Math.signum(power) * maxOut;
            }
        }

        // Arranque suave y tope de potencia.
        double maxNow = Math.min(MAX_TURRET_POWER,
                SOFT_START_POWER + (MAX_TURRET_POWER - SOFT_START_POWER) * startTimer.seconds() / SOFT_START_S);
        power = clamp(power, maxNow);

        // Corte de seguridad para los cables (también a mano).
        if ((turretAngle >= ANGLE_MAX && power > 0) || (turretAngle <= ANGLE_MIN && power < 0)) {
            power = 0.0;
        }
        turret.setPower(power);
    }

    public void stop() {
        turret.setPower(0.0);
    }

    public String getMode() { return mode; }
    public double getAngle() { return turretAngle; }
    public double getTarget() { return turretTarget; }
    public boolean isInverted() { return turretSign > 0 == TURRET_POSITIVE_IS_CLOCKWISE; }

    private static boolean isFinite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    private static double clamp(double value, double maxAbs) {
        return Math.max(-maxAbs, Math.min(maxAbs, value));
    }
}
