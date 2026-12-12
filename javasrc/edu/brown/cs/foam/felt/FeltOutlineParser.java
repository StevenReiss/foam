/********************************************************************************/
/*                                                                              */
/*              FeltOutlineParser.java                                          */
/*                                                                              */
/*      Parse outline mark-down documents                                       */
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



package edu.brown.cs.foam.felt;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import edu.brown.cs.ivy.file.IvyLog;

class FeltOutlineParser implements FeltConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private Path            for_file;
private FeltManager  felt_manager;

// Matches headings: ## I. OVERVIEW AND SCOPE  OR  ### I.A. System Purpose
private static final Pattern HEADING_PATTERN =
   Pattern.compile("^(#{1,6})\\s+(?:([IVXLCDM0-9]+(?:\\.[A-Za-z0-9]+)*)\\.?\\s+)?(.*)$");




/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FeltOutlineParser(FeltManager fm,File f) 
{
   felt_manager = fm;
   for_file = f.toPath();
}


/********************************************************************************/
/*                                                                              */
/*      Parsing method                                                          */
/*                                                                              */
/********************************************************************************/

FeltElement parse()
{
   List<String> lines;
   try {
      lines = Files.readAllLines(for_file);
    }
   catch (IOException e) {
      IvyLog.logE("FELT","Problem reading outline file ",e);
      return null;
    }
   Deque<FeltElement> stack = new ArrayDeque<>();
   Map<FeltElement,Integer> depthmap = new HashMap<>();
   
   String enm = for_file.getFileName().toString();
   int idx = enm.indexOf(".");
   if (idx > 0) enm = enm.substring(0,idx);   
   FeltElement root = new FeltElement(felt_manager.getProjectName(),
         enm,
         FoamElementType.DOCUMENT);
   root.setFile(for_file.toFile());
   depthmap.put(root,0);
   stack.push(root);
   FeltElement lastnode = null;
   boolean incodeblock = false;
  
   int lno = 0;
   for (String line : lines) {
      ++lno;
      if (line.isBlank()) continue;
      String trimmed = line.trim();
      if (trimmed.startsWith("```")) {
         incodeblock = !incodeblock;
         if (lastnode != null) {
            lastnode.append(line);
          }
         continue;
       }
      else if (incodeblock) {
         if (lastnode !=  null) {
            lastnode.append(line);
          }
         continue;
       }
      Matcher headingMatcher = HEADING_PATTERN.matcher(trimmed);
      if (headingMatcher.matches()) {
         int depth = headingMatcher.group(1).length();
         String id = "";
         if (headingMatcher.group(2) != null) {
            id = headingMatcher.group(2).trim();
          }
         String text = headingMatcher.group(3).trim();
         while (depthmap.get(stack.peek()) >= depth) {
            stack.pop();
          }
         if (lastnode != null && lastnode != root) {
            lastnode.setEndLine(lno);
          }
         FeltElement par = stack.peek();
         FeltElement current = new FeltElement(id,
               FoamElementType.OUTLINE_PORTION,par);
         current.setLongName(text);
         depthmap.put(current,depth);
         current.setStartLine(lno);
         stack.push(current);
         lastnode = current;
         continue;
       }
      
      if (lastnode != null) {
         lastnode.appendLine(trimmed);
       }
    }
   
   return root;
}


}       // end of class FeltOutlineParser




/* end of FeltOutlineParser.java */

