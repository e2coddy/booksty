// Booksty 3.1.4: shared edge-scrolling geometry for mouse, touch and stylus drag.
// A frame-based delta (not a one-shot scroll) lets the screen keep moving while
// the pointer is held still against its edge.
export function edgeAutoScrollDelta(position, start, end, frameMs=16, activation=88, maximumPxPerSecond=1020) {
  if (![position,start,end,frameMs,activation,maximumPxPerSecond].every(Number.isFinite)
    || end<=start || activation<=0 || maximumPxPerSecond<=0 || frameMs<=0) return 0;
  // Do not scroll when the pointer has been dragged far outside the viewport.
  if (position<start-32 || position>end+32) return 0;
  const zone=Math.min(activation,(end-start)*0.45);
  const fromStart=Math.max(0,position-start), fromEnd=Math.max(0,end-position);
  if (fromStart>=zone && fromEnd>=zone) return 0;
  const side=fromStart<fromEnd ? -1 : 1;
  const distance=side<0 ? fromStart : fromEnd;
  const closeness=1-distance/zone;
  // Minimum movement is small near the boundary of the active zone, full speed at the edge.
  return side * maximumPxPerSecond * closeness * closeness * Math.min(frameMs,50)/1000;
}
