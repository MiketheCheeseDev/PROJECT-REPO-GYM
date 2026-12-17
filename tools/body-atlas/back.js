// Back view, right half (x >= 50).
const G = require('./geo');
const { B, bound, curve, U, E, Lto, assemble, sym } = G;
const front = require('./front');

function build() {
  const S = front.silhouette('K'); // same outline as the front
  const s = (x, y) => ({ on: 'KSIL', near: [x, y] });
  const u = (b, x, y) => U(b, x, y);
  const parts = [];
  const add = (name, muscle, segs, mirror = true) => parts.push({ name, muscle, segs, mirror });

  const uArmpit = U('KSIL', 67.4, 57.6);
  const uTorsoTop = U('KSIL', 65.8, 58.4);
  const uAcromion = U('KSIL', 69.6, 41.6);
  const acromion = { on: 'KSIL', u: uAcromion };
  const armpit = { on: 'KSIL', u: uArmpit };

  // neck and traps
  curve('OC', [[50, 27.4], [52.6, 27.6], [54.4, 28.4], s(55.3, 29.6)]);
  curve('NTB', [s(55.6, 32.6), [53.8, 33.8], [51.8, 34.6], [50, 34.8]]);
  curve('UM', [acromion, [63.6, 43.4], [56.6, 45.6], [50, 46.6]]);
  curve('SS', [acromion, [66, 44.6], [62.6, 48.4], [59.2, 51.4]]);
  curve('LT', [{ on: 'SS', u: 1 }, [56.4, 58.6], [53.4, 68.6], [50, 77.4]]);

  // shoulder and arm
  curve('DLB', [{ on: 'SS', near: [65.4, 45.8] }, [66.4, 50.6], [67, 54.6], armpit,
    [70.2, 60.4], [73, 63.8], [75.4, 66.8], 'L', s(78, 67.4)]);
  curve('DSB', [{ on: 'SS', near: [68.2, 42.9] }, [73.2, 47], [74.8, 57], { on: 'DLB', near: [75.4, 66.8] }]);
  curve('ELB', [s(70.4, 85), [72.6, 83.4], [76.4, 83.4], s(79.1, 85)]);
  curve('TS', [{ on: 'DLB', near: [71.2, 61.6] }, [72.4, 70], [74, 78], { on: 'ELB', near: [74.8, 83.6] }]);
  curve('WRB', [s(75.3, 113.6), [77, 114.4], [79, 114.4], s(80.4, 114)]);
  curve('FBB', [{ on: 'ELB', near: [73.2, 83.7] }, [74.6, 96], [77.2, 106], { on: 'WRB', near: [78.2, 114.4] }]);

  // scapula
  curve('MB', [{ on: 'SS', u: 1 }, [59.8, 56], [60.2, 61], [60.6, 65.4]]);
  curve('TI', [{ on: 'MB', u: 1 }, [62.6, 62.4], [64.8, 59.4], { on: 'DLB', near: [66.8, 54.6] }]);
  curve('TL', [s(65.5, 64.4), [64.2, 65.6], [62.4, 66.2], { on: 'MB', u: 1 }]);
  curve('LA', [{ on: 'MB', u: 1 }, [58.8, 66.4], [56.6, 67.6], { on: 'LT', near: [54.2, 68] }]);

  // lower back, flank, glutes
  curve('ET', [{ on: 'LT', u: 1 }, [51.4, 76.2], [52.8, 75.4], [53.8, 75.2]]);
  curve('ELE', [{ on: 'ET', u: 1 }, [55, 82], [55.6, 90], [55.3, 95.4], [55, 98.8], [53.2, 101.4], [50, 102.2]]);
  curve('LB', [s(63.6, 89.6), [61, 86.6], [58, 83.2], { on: 'ELE', near: [55.1, 80.6] }]);
  curve('IC', [s(64.9, 96.4), [62.6, 95], [58.6, 95.2], { on: 'ELE', near: [55.3, 96.6] }]);
  curve('MM', [{ on: 'IC', u: 1 }, [59.2, 100.6], [63.8, 104.8], s(67.3, 110.6)]);
  curve('GF', [s(50.9, 121.8), [53.6, 125.4], [61.4, 125.8], s(67.4, 118.8)]);

  // thigh, knee, calf
  curve('KBL', [s(62.3, 155.4), [60, 153.4], [54.4, 153.4], s(52.3, 156.4)]);
  curve('HB', [{ on: 'GF', near: [58.6, 124.2] }, [59.8, 136], [59.4, 146], { on: 'KBL', near: [58, 153.8] }]);
  curve('ADB', [{ on: 'GF', near: [53.6, 123.4] }, [53.8, 130], [52.8, 136], s(51.2, 141.6)]);
  curve('CT', [s(52.3, 163.4), [55, 162.2], [59.6, 162.2], s(62.6, 163.6)]);
  curve('CS', [{ on: 'CT', near: [57.4, 162.4] }, [57.6, 171], [57.4, 180], [57, 185.4]]);
  curve('MBOT', [{ on: 'CS', u: 1 }, [55.4, 189], [53.6, 192.2], s(51.6, 195)]);
  curve('LBOT', [{ on: 'CS', u: 1 }, [58.6, 187.4], [60.2, 188.6], s(61.5, 189.6)]);
  curve('ANB', [s(52.8, 204.6), [54.6, 205.4], [56.8, 205.4], s(58.4, 204.6)]);

  // ---- cells
  add('neck', null, sym(assemble([
    E('OC', 'start', 'end'),
    E('KSIL', u('KSIL', ...B.OC.at(B.OC.n)), u('KSIL', ...B.NTB.at(0))),
    E('NTB', 'start', 'end'),
  ], false, 'neck')), false);

  add('traps upper', 'TRAPS', assemble([
    E('NTB', 'end', 'start'),
    E('KSIL', u('KSIL', ...B.NTB.at(0)), uAcromion),
    E('UM', 'start', 'end'),
    Lto([50, 34.8]),
  ], true, 'traps upper'));

  add('traps middle', 'TRAPS', assemble([
    E('UM', 'end', 'start'),
    E('SS', 'start', 'end'),
    E('LT', 'start', 'end'),
    Lto([50, 46.6]),
  ], true, 'traps middle'));

  const ssDSB = B.SS.near(...B.DSB.at(0));
  const ssDLB = B.SS.near(...B.DLB.at(0));
  const dlbDSB = B.DLB.near(...B.DSB.at(B.DSB.n));
  const dlbTS = B.DLB.near(...B.TS.at(0));
  const dlbTI = B.DLB.near(...B.TI.at(B.TI.n));
  const dlbArm = 1; // the armpit ends the first segment
  const uDlbOut = u('KSIL', ...B.DLB.at(B.DLB.n));

  add('side delts', 'SIDE_DELTS', assemble([
    E('KSIL', uAcromion, uDlbOut),
    E('DLB', 'end', dlbDSB),
    E('DSB', 'end', 'start'),
    E('SS', ssDSB, 'start'),
  ], true, 'side delts'));

  add('rear delts', 'REAR_DELTS', assemble([
    E('SS', ssDSB, ssDLB),
    E('DLB', 'start', dlbDSB),
    E('DSB', 'end', 'start'),
  ], true, 'rear delts'));

  const elTS = B.ELB.near(...B.TS.at(B.TS.n));
  const elFB = B.ELB.near(...B.FBB.at(0));
  const uElIn = u('KSIL', ...B.ELB.at(0)), uElOut = u('KSIL', ...B.ELB.at(B.ELB.n));
  add('triceps long head', 'TRICEPS', assemble([
    E('DLB', dlbArm, dlbTS),
    E('TS', 'start', 'end'),
    E('ELB', elTS, 'start'),
    E('KSIL', uElIn, uArmpit),
  ], true, 'triceps long'));
  add('triceps lateral head', 'TRICEPS', assemble([
    E('TS', 'end', 'start'),
    E('DLB', dlbTS, 'end'),
    E('KSIL', uDlbOut, uElOut),
    E('ELB', 'end', elTS),
  ], true, 'triceps lateral'));

  const wrFB = B.WRB.near(...B.FBB.at(B.FBB.n));
  const uWrIn = u('KSIL', ...B.WRB.at(0)), uWrOut = u('KSIL', ...B.WRB.at(B.WRB.n));
  add('forearm inner edge', 'FOREARMS', assemble([
    E('ELB', 'start', elFB),
    E('FBB', 'start', 'end'),
    E('WRB', wrFB, 'start'),
    E('KSIL', uWrIn, uElIn),
  ], true, 'forearm inner'));
  add('forearm extensors', 'FOREARMS', assemble([
    E('FBB', 'end', 'start'),
    E('ELB', elFB, 'end'),
    E('KSIL', uElOut, uWrOut),
    E('WRB', 'end', wrFB),
  ], true, 'forearm extensors'));
  add('hand', null, assemble([
    E('KSIL', uWrOut, uWrIn),
    E('WRB', 'start', 'end'),
  ], true, 'hand'));

  // scapula muscles
  const ltLA = B.LT.near(...B.LA.at(B.LA.n));
  const uTL = u('KSIL', ...B.TL.at(0));
  add('infraspinatus', 'UPPER_BACK', assemble([
    E('SS', ssDLB, 'end'),
    E('MB', 'start', 'end'),
    E('TI', 'start', 'end'),
    E('DLB', dlbTI, 'start'),
  ], true, 'infraspinatus'));
  add('teres', 'UPPER_BACK', assemble([
    E('TI', 'start', 'end'),
    E('DLB', dlbTI, dlbArm),
    E('KSIL', uArmpit, uTL),
    E('TL', 'start', 'end'),
  ], true, 'teres'));
  add('rhomboids', 'UPPER_BACK', assemble([
    E('MB', 'start', 'end'),
    E('LA', 'start', 'end'),
    E('LT', ltLA, 'start'),
  ], true, 'rhomboids'));

  const uLB = u('KSIL', ...B.LB.at(0));
  const eleLB = B.ELE.near(...B.LB.at(B.LB.n));
  const eleIC = B.ELE.near(...B.IC.at(B.IC.n));
  add('lats', 'LATS', assemble([
    E('KSIL', uTL, uLB),
    E('LB', 'start', 'end'),
    E('ELE', eleLB, 'start'),
    E('ET', 'end', 'start'),
    E('LT', 'end', ltLA),
    E('LA', 'end', 'start'),
    E('TL', 'end', 'start'),
  ], true, 'lats'));

  add('lower back', 'LOWER_BACK', assemble([
    E('ET', 'start', 'end'),
    E('ELE', 'start', 'end'),
    Lto([50, 77.4]),
  ], true, 'lower back'));

  const uIC = u('KSIL', ...B.IC.at(0));
  const icMM = B.IC.n;
  const uMM = u('KSIL', ...B.MM.at(B.MM.n));
  add('obliques', 'OBLIQUES', assemble([
    E('LB', 'end', 'start'),
    E('KSIL', uLB, uIC),
    E('IC', 'start', 'end'),
    E('ELE', eleIC, eleLB),
  ], true, 'obliques back'));

  add('glutes medius', 'GLUTES', assemble([
    E('IC', 'start', icMM),
    E('MM', 'start', 'end'),
    E('KSIL', uMM, uIC),
  ], true, 'glute med'));

  const uGFi = u('KSIL', ...B.GF.at(0)), uGFo = u('KSIL', ...B.GF.at(B.GF.n));
  const uCrotch = B.KSIL.n;
  add('glutes maximus', 'GLUTES', assemble([
    E('ELE', eleIC, 'end'),
    Lto([50, 112.5]),
    E('KSIL', uCrotch, uGFi),
    E('GF', 'start', 'end'),
    E('KSIL', uGFo, uMM),
    E('MM', 'end', 'start'),
  ], true, 'glute max'));

  const gfHB = B.GF.near(...B.HB.at(0));
  const gfAD = B.GF.near(...B.ADB.at(0));
  const kbHB = B.KBL.near(...B.HB.at(B.HB.n));
  const uKbO = u('KSIL', ...B.KBL.at(0)), uKbI = u('KSIL', ...B.KBL.at(B.KBL.n));
  const uAD = u('KSIL', ...B.ADB.at(B.ADB.n));
  add('hamstrings outer', 'HAMSTRINGS', assemble([
    E('GF', gfHB, 'end'),
    E('KSIL', uGFo, uKbO),
    E('KBL', 'start', kbHB),
    E('HB', 'end', 'start'),
  ], true, 'ham outer'));
  add('hamstrings inner', 'HAMSTRINGS', assemble([
    E('GF', gfAD, gfHB),
    E('HB', 'start', 'end'),
    E('KBL', kbHB, 'end'),
    E('KSIL', uKbI, uAD),
    E('ADB', 'end', 'start'),
  ], true, 'ham inner'));
  add('adductors', 'ADDUCTORS', assemble([
    E('GF', 'start', gfAD),
    E('ADB', 'start', 'end'),
    E('KSIL', uAD, uGFi),
  ], true, 'adductor back'));

  const uCtI = u('KSIL', ...B.CT.at(0)), uCtO = u('KSIL', ...B.CT.at(B.CT.n));
  add('knee', null, assemble([
    E('KBL', 'start', 'end'),
    E('KSIL', uKbI, uCtI),
    E('CT', 'start', 'end'),
    E('KSIL', uCtO, uKbO),
  ], true, 'knee back'));

  const ctCS = B.CT.near(...B.CS.at(0));
  const uMb = u('KSIL', ...B.MBOT.at(B.MBOT.n)), uLb = u('KSIL', ...B.LBOT.at(B.LBOT.n));
  const uAnI = u('KSIL', ...B.ANB.at(0)), uAnO = u('KSIL', ...B.ANB.at(B.ANB.n));
  add('calves inner head', 'CALVES', assemble([
    E('CT', 'start', ctCS),
    E('CS', 'start', 'end'),
    E('MBOT', 'start', 'end'),
    E('KSIL', uMb, uCtI),
  ], true, 'calf medial'));
  add('calves outer head', 'CALVES', assemble([
    E('CT', ctCS, 'end'),
    E('KSIL', uCtO, uLb),
    E('LBOT', 'end', 'start'),
    E('CS', 'end', 'start'),
  ], true, 'calf lateral'));
  add('soleus', 'CALVES', assemble([
    E('LBOT', 'start', 'end'),
    E('KSIL', uLb, uAnO),
    E('ANB', 'end', 'start'),
    E('KSIL', uAnI, uMb),
    E('MBOT', 'end', 'start'),
  ], true, 'soleus'));
  add('foot', null, assemble([
    E('ANB', 'start', 'end'),
    E('KSIL', uAnO, uAnI),
  ], true, 'foot back'));

  return { sil: sym(S.sub(0, S.n)), parts };
}

module.exports = { build };
