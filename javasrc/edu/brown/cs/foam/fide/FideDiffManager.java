/********************************************************************************/
/*                                                                              */
/*              FideDiffManager.java                                            */
/*                                                                              */
/*      description of class                                                    */
/*                                                                              */
/********************************************************************************/
/*      Copyright 2025 Brown University -- Steven P. Reiss                    */
/*********************************************************************************
 *  Copyright 2025, Brown University, Providence, RI.                            *
 *                                                                               *
 *                        All Rights Reserved                                    *
 *                                                                               *
 * This program and the accompanying materials are made available under the      *
 * terms of the Eclipse Public License v1.0 which accompanies this distribution, *
 * and is available at                                                           *
 *      http://www.eclipse.org/legal/epl-v10.html                                *
 *                                                                               *
 ********************************************************************************/



package edu.brown.cs.foam.fide;


import edu.brown.cs.foam.foam.FoamDifferenceEngine;
import edu.brown.cs.foam.foam.FoamException;

class FideDiffManager implements FoamDifferenceEngine, FideConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private FideSystem      foam_main;
private FideVersionManager version_manager;



/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FideDiffManager(FideSystem fs)
{
   foam_main = fs;
   version_manager = foam_main.getVersionManager();
}



/********************************************************************************/
/*                                                                              */
/*      Compute differences between specifications                              */
/*                                                                              */
/********************************************************************************/

@Override public String computeDifferences(FoamDocumentType spec,
      String version1,String version2)
   throws FoamException
{
   String fnm = SPEC_TYPES.get(spec);
   if (fnm == null) {
      throw new FoamException("Unknown specification type " + spec);
    }
   
   String v1 = computeGitVersion(version1);
   String v2 = computeGitVersion(version2);
   String diffs = version_manager.getDifferences(fnm,v1,v2);
   
   return diffs;
}



private String computeGitVersion(String v) throws FoamException
{
   if (v == null || v.isBlank() || v.equals("*")) return "";
   if (v == "0") return version_manager.getCurrentVersion();
   if (v.startsWith("-") || v.startsWith("+")) {
      try {
         int delta = Integer.parseInt(v);
         String v1 = version_manager.getDeltaVersion(delta);
         if (v1 == null) {
            throw new FoamException("Delta too far away");
          }
         return v1;
       }
      catch (NumberFormatException e) {
         throw new FoamException("Bad version number",e);
       }
    }
   return v;
}


/********************************************************************************/
/*                                                                              */
/*      Abstract Method Implementations                                         */
/*                                                                              */
/********************************************************************************/





@Override public String getCurrentDifferences(String arg0)
{
   // method body goes here

   return null;
}






@Override public String computeSmartDifferences(String arg0)
{
   // method body goes here

   return null;
}






@Override public String getPreviousElementVersion(String arg0,String arg1,String arg2)
{
   // method body goes here

   return null;
}






}       // end of class FideDiffManager




/* end of FideDiffManager.java */

