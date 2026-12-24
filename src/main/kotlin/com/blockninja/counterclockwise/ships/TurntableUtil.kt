package com.blockninja.counterclockwise.ships

import com.simibubi.create.content.kinetics.turntable.TurntableBlockEntity
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.server.level.ServerLevel
import org.joml.Matrix3d
import org.joml.Vector3d
import org.joml.Vector3dc
import org.valkyrienskies.core.api.ships.PhysShip
import org.valkyrienskies.core.api.ships.ServerShip
import org.valkyrienskies.core.api.ships.Ship
import org.valkyrienskies.core.api.util.PhysTickOnly
import org.valkyrienskies.core.api.world.PhysLevel
import org.valkyrienskies.mod.common.getShipManagingPos
import org.valkyrienskies.mod.common.getShipsIntersecting
import org.valkyrienskies.mod.common.transformAabbToWorld
import org.valkyrienskies.mod.common.util.toJOML
import java.util.concurrent.ConcurrentHashMap

object TurntableUtil {
    var queuedTurntables: ConcurrentHashMap<Long, TurntableData> = ConcurrentHashMap()

    fun processTurntable(self: TurntableBlockEntity) {
        val level = self.getLevel() as ServerLevel? ?: return
        val aabb = self.getRenderBoundingBox().inflate(0.0, 0.1, 0.0)

        // RPM
        val speed = self.getSpeed()
        if (speed == 0f) return

        val speedRads = rpmToRads(speed)

        // 2.0*Math.PI*(1.0/2.0)*(speed/60.0);
        var pos = self.blockPos.center.toJOML()

        val ships: Iterable<Ship> = level.getShipsIntersecting(level.transformAabbToWorld(aabb))
        val ids = ArrayList<Long>()
        ships.forEach { ship ->
            if (ship !is ServerShip) return@forEach
            ids.add(ship.id)
        }

        val up = Vector3d(0.0, 1.0, 0.0)
        val ship = level.getShipManagingPos(self.blockPos)
        if (ship != null) {
            ids.remove(ship.id)
            ship.shipToWorld.transformDirection(up)
            pos = ship.shipToWorld.transformPosition(Vector3d(pos))
        }
        queuedTurntables[self.blockPos.asLong()] = TurntableData(pos, up, speedRads, ids)
    }

    fun debugVector(level: ServerLevel, vec: Vector3dc, position: Vector3dc?, type: ParticleOptions) {
        for (i in 0..9) {
            val factor = i / 5.0
            val halfPos = vec.mul(factor, Vector3d()).add(position)
            level.sendParticles<ParticleOptions?>(
                type,
                halfPos.x, halfPos.y, halfPos.z,
                1,  // particle count
                0.0, 0.0, 0.0,  // position spread
                0.0 // speed
            )
        }
    }

    fun rpmToRads(rpm: Float): Double {
        return rpm * (2.0 * Math.PI / 60.0)
    }

    @OptIn(PhysTickOnly::class)
    fun onPhysTick(physLevel: PhysLevel) {
        queuedTurntables.forEach { (l, data) ->
            data.ships.forEach { shipId ->
                val ship = physLevel.getShipById(shipId) ?: return@forEach
                processShip(ship, data.position, data.axis, data.speedRads)
            }
        }
    }

    /**
     * Flattens `v` to the plane 90 degrees to `n` (e.g. `n` is "up" for the planes normal).
     *
     * Mutates the `v` vector in-place, and returns it.
     */
    fun flattenVector(v: Vector3d, n: Vector3d): Vector3d {
        return v.sub(Vector3d(n).mul(v.dot(n)))
    }

    // TODO: Doesn't work very well with multiple turntables acting on the same ship
    // TODO: Make it work when the turntable is also, itself, on a ship
    @OptIn(PhysTickOnly::class)
    fun processShip(
        ship: PhysShip, turntablePos: Vector3dc, axis: Vector3dc,
        speedRads: Double
    ) {
        val m = ship.mass
        val com = ship.transform.positionInWorld
        val upNormal = axis.normalize(Vector3d()) // turntable up, world space

        // Speed of vs physics tick
        val dt = 1.0 / 60.0

        // COM to Pivot point, but on the `n`/up plane
        val radiusVec = flattenVector(turntablePos.sub(com, Vector3d()), upNormal)

        // From the turntables speed (in radians), calculate the rotational velocity we should be targeting
        val vTarget = upNormal.cross(radiusVec.negate(Vector3d()), Vector3d()).mul(speedRads)
        val dv = flattenVector(vTarget.sub(ship.velocity, Vector3d()), upNormal)

        // TODO: cap dv magnitude here

        // Predict/calculate how much velocity we're going to have next tick if we only applied the torque
        val tangent = upNormal.cross(radiusVec, Vector3d())
        val wn = ship.angularVelocity.dot(upNormal)
        val vC = flattenVector(Vector3d(ship.velocity).add(dv), upNormal)
            .add(Vector3d(tangent).mul(wn))
        // TODO: subtract turntable velocity at C here
        val b = vC.negate()

        // Magic moment of inertia stuff that I still don't fully understand
        val iLocalInv = Matrix3d(ship.momentOfInertia).invert()
        val rot = Matrix3d().set(ship.transform.shipToWorldRotation)
        val iWorldInv = rot.mul(iLocalInv, Matrix3d()).mul(rot.transpose(Matrix3d()))
        val inn = iWorldInv.transform(Vector3d(upNormal)).dot(upNormal)

        val denom = 1.0 / m + inn * tangent.lengthSquared()
        val J = Vector3d(b)
            .sub(Vector3d(tangent).mul(inn * tangent.dot(b) / denom))
            .mul(m)

        // Apply two forces. One offset from com, at pivot point, to push it "around" the circle. And one at center of mass, to push it "back"
        // so it doesn't "escape" the circles center
        ship.applyWorldForceToBodyPos(dv.mul(m / dt, Vector3d()), Vector3d())
        val applyPoint = Vector3d(com).add(radiusVec)
        ship.applyWorldForce(J.div(dt, Vector3d()), applyPoint)
    }

    @JvmRecord
    data class TurntableData(val position: Vector3dc, val axis: Vector3dc, val speedRads: Double, val ships: MutableList<Long>)
}