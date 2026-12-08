import { useEffect, useRef } from 'react';

interface VerificationGeofenceMapProps {
  registeredLat: number;
  registeredLng: number;
  capturedLat: number;
  capturedLng: number;
  geofenceRadiusMeters: number;
  distanceMeters: number;
  accuracyMeters: number;
}

/**
 * Leaflet + OpenStreetMap geofence visualization plotting:
 *  - Registered property pin (slate/navy)
 *  - Captured live photo GPS pin (emerald if inside geofence, crimson if outside)
 *  - Geofence radius circle around registered property coordinates
 *  - Dashed distance line connecting the two pins
 */
export function VerificationGeofenceMap({
  registeredLat,
  registeredLng,
  capturedLat,
  capturedLng,
  geofenceRadiusMeters,
  distanceMeters,
  accuracyMeters,
}: VerificationGeofenceMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<import('leaflet').Map | null>(null);

  const withinRadius = distanceMeters <= geofenceRadiusMeters;

  useEffect(() => {
    const el = containerRef.current;
    if (!el || typeof window === 'undefined' || !el.getBoundingClientRect) {
      return;
    }

    let cancelled = false;

    void (async () => {
      try {
        const leafletMod = await import('leaflet');
        const L = leafletMod.default ?? leafletMod;
        if (cancelled || !containerRef.current) return;

        const map = L.map(containerRef.current, {
          center: [registeredLat, registeredLng],
          zoom: 18,
          scrollWheelZoom: false,
        });

        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
          attribution: '&copy; OpenStreetMap contributors',
          maxZoom: 19,
        }).addTo(map);

        // Geofence circle centered on registered property coordinates
        const circle = L.circle([registeredLat, registeredLng], {
          radius: geofenceRadiusMeters,
          color: '#2563EB',
          fillColor: '#3B82F6',
          fillOpacity: 0.14,
          weight: 2,
        }).addTo(map);

        // Registered property marker
        const registeredMarker = L.circleMarker([registeredLat, registeredLng], {
          radius: 8,
          color: '#1E293B',
          fillColor: '#1E293B',
          fillOpacity: 1,
          weight: 2,
        })
          .bindPopup(
            `<strong>Registered Property Pin</strong><br/>${registeredLat.toFixed(6)}, ${registeredLng.toFixed(6)}<br/>Geofence Radius: ${geofenceRadiusMeters.toFixed(0)} m`
          )
          .addTo(map);

        // Captured photo GPS marker
        const capturedMarker = L.circleMarker([capturedLat, capturedLng], {
          radius: 8,
          color: withinRadius ? '#047857' : '#B91C1C',
          fillColor: withinRadius ? '#10B981' : '#EF4444',
          fillOpacity: 1,
          weight: 2,
        })
          .bindPopup(
            `<strong>Captured Photo GPS Pin</strong><br/>${capturedLat.toFixed(6)}, ${capturedLng.toFixed(6)}<br/>Distance: ${distanceMeters.toFixed(1)} m<br/>Estimated Accuracy: ±${accuracyMeters.toFixed(1)} m`
          )
          .addTo(map);

        // Connecting dashed line
        L.polyline(
          [
            [registeredLat, registeredLng],
            [capturedLat, capturedLng],
          ],
          {
            color: withinRadius ? '#059669' : '#DC2626',
            weight: 2,
            dashArray: '6, 6',
          }
        ).addTo(map);

        // Fit both circle and markers cleanly in viewport
        const bounds = L.latLngBounds([
          [registeredLat, registeredLng],
          [capturedLat, capturedLng],
        ]);
        try {
          bounds.extend(circle.getBounds());
        } catch {
          // Ignore if jsdom cannot compute projected circle bounds
        }
        if (bounds.isValid()) {
          map.fitBounds(bounds, { padding: [32, 32], maxZoom: 18 });
        }

        registeredMarker.bringToFront();
        capturedMarker.bringToFront();
        mapRef.current = map;
      } catch {
        // Graceful degradation in headless jsdom environments where Canvas/SVG layout is absent
        mapRef.current = null;
      }
    })();

    return () => {
      cancelled = true;
      if (mapRef.current) {
        mapRef.current.remove();
        mapRef.current = null;
      }
    };
  }, [
    registeredLat,
    registeredLng,
    capturedLat,
    capturedLng,
    geofenceRadiusMeters,
    distanceMeters,
    accuracyMeters,
    withinRadius,
  ]);

  return (
    <div className="space-y-2.5" data-testid="verification-geofence-map-card">
      <div
        ref={containerRef}
        data-testid="verification-leaflet-map"
        aria-label="Geofence map showing registered property pin, captured photo GPS pin, and geofence radius"
        className="h-64 w-full overflow-hidden rounded-xl border border-[#E4E4E7] bg-[#F4F4F5]"
      />
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-[#52525B]">
        <div className="flex flex-wrap items-center gap-3">
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full bg-[#1E293B]" />
            Registered ({registeredLat.toFixed(5)}, {registeredLng.toFixed(5)})
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span
              className={`h-2.5 w-2.5 rounded-full ${withinRadius ? 'bg-[#10B981]' : 'bg-[#EF4444]'}`}
            />
            Captured ({capturedLat.toFixed(5)}, {capturedLng.toFixed(5)})
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full border border-[#2563EB] bg-[#3B82F6]/25" />
            Geofence {geofenceRadiusMeters.toFixed(0)} m
          </span>
        </div>
        <span className="font-semibold text-[#18181B]">
          Distance: {distanceMeters.toFixed(1)} m (GPS ±{accuracyMeters.toFixed(1)} m)
        </span>
      </div>
    </div>
  );
}
